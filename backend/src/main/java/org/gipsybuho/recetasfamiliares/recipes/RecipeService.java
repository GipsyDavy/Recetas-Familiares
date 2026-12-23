package org.gipsybuho.recetasfamiliares.recipes;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.gipsybuho.recetasfamiliares.common.api.PageResponse;
import org.gipsybuho.recetasfamiliares.families.FamilyEntity;
import org.gipsybuho.recetasfamiliares.families.FamilyMemberRepository;
import org.gipsybuho.recetasfamiliares.families.FamilyRepository;
import org.gipsybuho.recetasfamiliares.families.FamilyRole;
import org.gipsybuho.recetasfamiliares.photos.RecipeCoverProjection;
import org.gipsybuho.recetasfamiliares.photos.RecipePhotoEntity;
import org.gipsybuho.recetasfamiliares.photos.RecipePhotoRepository;
import org.gipsybuho.recetasfamiliares.users.UserEntity;
import org.gipsybuho.recetasfamiliares.users.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class RecipeService {

    private final RecipeRepository recipeRepository;
    private final RecipeIngredientRepository ingredientRepository;
    private final RecipeStepRepository stepRepository;
    private final RecipePhotoRepository photoRepository;
    private final FamilyRepository familyRepository;
    private final FamilyMemberRepository familyMemberRepository;
    private final UserRepository userRepository;
    private final org.gipsybuho.recetasfamiliares.activity.FamilyActivityService familyActivityService;

    public RecipeService(
            RecipeRepository recipeRepository,
            RecipeIngredientRepository ingredientRepository,
            RecipeStepRepository stepRepository,
            RecipePhotoRepository photoRepository,
            FamilyRepository familyRepository,
            FamilyMemberRepository familyMemberRepository,
            UserRepository userRepository,
            org.gipsybuho.recetasfamiliares.activity.FamilyActivityService familyActivityService
    ) {
        this.recipeRepository = recipeRepository;
        this.ingredientRepository = ingredientRepository;
        this.stepRepository = stepRepository;
        this.photoRepository = photoRepository;
        this.familyRepository = familyRepository;
        this.familyMemberRepository = familyMemberRepository;
        this.userRepository = userRepository;
        this.familyActivityService = familyActivityService;
    }

    @Transactional(readOnly = true)
    public PageResponse<RecipeResponse> listRecipes(String familyId, String userId, int page, int size) {
        requireMembership(familyId, userId);
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "updatedAt"));
        Page<RecipeEntity> recipes = recipeRepository.findByFamily_IdAndDeletedFalse(familyId, pageable);
        Map<String, String> covers = coverUrlsByRecipeId(
                familyId,
                recipes.getContent().stream().map(RecipeEntity::getId).toList()
        );
        return new PageResponse<>(
                recipes.getContent().stream()
                        .map(recipe -> toResponse(recipe, covers.get(recipe.getId())))
                        .toList(),
                recipes.getNumber(),
                recipes.getSize(),
                recipes.getTotalElements(),
                recipes.getTotalPages()
        );
    }

    @Transactional
    public RecipeResponse createRecipe(String familyId, String userId, CreateRecipeRequest request) {
        requireEditor(familyId, userId);
        FamilyEntity family = familyRepository.findById(familyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Family not found"));
        UserEntity creator = requireUser(userId);
        RecipeEntity recipe = new RecipeEntity(
                family,
                creator,
                request.title().trim(),
                request.description() == null ? null : request.description().trim(),
                request.servings(),
                request.prepMinutes(),
                request.cookMinutes(),
                request.difficulty()
        );
        RecipeResponse response = toResponse(recipeRepository.save(recipe));
        familyActivityService.recordActivity(familyId, org.gipsybuho.recetasfamiliares.activity.FamilySection.RECIPE, userId);
        return response;
    }

    @Transactional(readOnly = true)
    public RecipeResponse getRecipe(String familyId, String recipeId, String userId) {
        requireMembership(familyId, userId);
        return toResponse(requireActiveRecipe(familyId, recipeId));
    }

    @Transactional
    public RecipeResponse updateRecipe(String familyId, String recipeId, String userId, UpdateRecipeRequest request) {
        requireEditor(familyId, userId);
        RecipeEntity recipe = requireLockedRecipe(familyId, recipeId);
        recipe.update(
                request.title().trim(),
                request.description() == null ? null : request.description().trim(),
                request.servings(),
                request.prepMinutes(),
                request.cookMinutes(),
                request.difficulty()
        );
        RecipeResponse response = toResponse(recipeRepository.save(recipe));
        familyActivityService.recordActivity(familyId, org.gipsybuho.recetasfamiliares.activity.FamilySection.RECIPE, userId);
        return response;
    }

    @Transactional
    public void deleteRecipe(String familyId, String recipeId, String userId) {
        requireEditor(familyId, userId);
        RecipeEntity recipe = requireLockedRecipe(familyId, recipeId);
        ingredientRepository.findByRecipe_IdAndDeletedFalseOrderByPositionAscIdAsc(recipeId)
                .forEach(RecipeIngredientEntity::softDelete);
        stepRepository.findByRecipe_IdAndDeletedFalseOrderByPositionAscIdAsc(recipeId)
                .forEach(RecipeStepEntity::softDelete);
        photoRepository.findByRecipe_IdAndDeletedFalseOrderByPositionAscIdAsc(recipeId)
                .forEach(RecipePhotoEntity::softDelete);
        recipe.softDelete();
        recipeRepository.save(recipe);
        familyActivityService.recordActivity(familyId, org.gipsybuho.recetasfamiliares.activity.FamilySection.RECIPE, userId);
    }

    @Transactional
    public RecipeResponse copyRecipe(String sourceFamilyId, String recipeId, String userId, CopyRecipeRequest request) {
        String targetFamilyId = request.targetFamilyId().trim();
        if (sourceFamilyId.equals(targetFamilyId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Target family must be different");
        }
        requireMembership(sourceFamilyId, userId);
        requireEditor(targetFamilyId, userId);

        RecipeEntity source = requireActiveRecipe(sourceFamilyId, recipeId);
        FamilyEntity targetFamily = familyRepository.findById(targetFamilyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Family write access denied"));
        UserEntity creator = requireUser(userId);
        RecipeEntity copy = recipeRepository.save(new RecipeEntity(
                targetFamily,
                creator,
                source.getTitle(),
                source.getDescription(),
                source.getServings(),
                source.getPrepMinutes(),
                source.getCookMinutes(),
                source.getDifficulty()
        ));

        List<RecipeIngredientEntity> ingredients = ingredientRepository
                .findByRecipe_IdAndDeletedFalseOrderByPositionAscIdAsc(source.getId())
                .stream()
                .map(ingredient -> new RecipeIngredientEntity(
                        copy,
                        ingredient.getPosition(),
                        ingredient.getName(),
                        ingredient.getQuantity(),
                        ingredient.getUnit(),
                        ingredient.getNote()
                ))
                .toList();
        List<RecipeStepEntity> steps = stepRepository
                .findByRecipe_IdAndDeletedFalseOrderByPositionAscIdAsc(source.getId())
                .stream()
                .map(step -> new RecipeStepEntity(
                        copy,
                        step.getPosition(),
                        step.getInstruction(),
                        step.getTimerMinutes()
                ))
                .toList();
        List<RecipePhotoEntity> photos = photoRepository
                .findByRecipe_IdAndDeletedFalseOrderByPositionAscIdAsc(source.getId())
                .stream()
                .map(photo -> new RecipePhotoEntity(
                        copy,
                        photo.getPosition(),
                        photo.getUrl(),
                        photo.getThumbnailUrl(),
                        photo.getCaption(),
                        photo.getContentType(),
                        photo.getSizeBytes(),
                        photo.getStoragePath()
                ))
                .toList();
        ingredientRepository.saveAll(ingredients);
        stepRepository.saveAll(steps);
        photoRepository.saveAll(photos);
        if (!ingredients.isEmpty() || !steps.isEmpty() || !photos.isEmpty()) {
            copy.markContentChanged();
            recipeRepository.save(copy);
        }
        return toResponse(copy);
    }

    private UserEntity requireUser(String userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
    }

    private void requireMembership(String familyId, String userId) {
        if (!familyMemberRepository.existsByFamily_IdAndUser_IdAndDeletedFalse(familyId, userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Family access denied");
        }
    }

    private void requireEditor(String familyId, String userId) {
        if (!familyMemberRepository.existsByFamily_IdAndUser_IdAndRoleInAndDeletedFalse(
                familyId,
                userId,
                List.of(FamilyRole.OWNER, FamilyRole.ADMIN)
        )) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Family write access denied");
        }
    }

    private RecipeEntity requireLockedRecipe(String familyId, String id) {
        return recipeRepository.findLockedByIdAndFamily_IdAndDeletedFalse(id, familyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Recipe not found"));
    }

    private RecipeEntity requireActiveRecipe(String familyId, String recipeId) {
        return recipeRepository.findByIdAndFamily_IdAndDeletedFalse(recipeId, familyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Recipe not found"));
    }

    private RecipeResponse toResponse(RecipeEntity recipe) {
        return toResponse(recipe, coverUrlOf(recipe));
    }

    private RecipeResponse toResponse(RecipeEntity recipe, String coverThumbnailUrl) {
        return new RecipeResponse(
                recipe.getId(),
                recipe.getFamilyId(),
                recipe.getTitle(),
                recipe.getDescription(),
                recipe.getServings(),
                recipe.getPrepMinutes(),
                recipe.getCookMinutes(),
                recipe.getDifficulty(),
                recipe.getCreatedAt(),
                recipe.getUpdatedAt(),
                recipe.getSyncVersion(),
                recipe.isDeleted(),
                recipe.getCreatedByUserId(),
                recipe.getCreatedByDisplayName(),
                coverThumbnailUrl
        );
    }

    /**
     * Portada de una sola receta. Pasa por coverUrlsByRecipeId con un lote de un elemento
     * para que exista una unica resolucion de portada (mismo desempate, misma consulta):
     * listado y detalle no pueden discrepar porque ya no son dos caminos distintos.
     */
    private String coverUrlOf(RecipeEntity recipe) {
        return coverUrlsByRecipeId(recipe.getFamilyId(), List.of(recipe.getId())).get(recipe.getId());
    }

    private Map<String, String> coverUrlsByRecipeId(String familyId, Collection<String> recipeIds) {
        if (recipeIds.isEmpty()) {
            return Map.of();
        }
        Map<String, String> covers = new LinkedHashMap<>();
        for (RecipeCoverProjection candidate : photoRepository.findCoverCandidates(familyId, recipeIds)) {
            // La consulta llega ordenada por position y luego por id ascendente, asi que la
            // primera fila de cada receta es su portada de forma determinista. putIfAbsent
            // conserva esa y descarta el resto.
            covers.putIfAbsent(candidate.getRecipeId(), preferredCoverUrl(candidate));
        }
        return covers;
    }

    private static String preferredCoverUrl(RecipeCoverProjection photo) {
        return photo.getThumbnailUrl() != null && !photo.getThumbnailUrl().isBlank()
                ? photo.getThumbnailUrl()
                : photo.getUrl();
    }
}
