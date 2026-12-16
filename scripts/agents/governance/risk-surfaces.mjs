const highRisk = [
  /^(?:agents|claude|gemini|handoff|macro-prompt-recetas-familia)\.md$/,
  /^(?:\.agents|\.github|infra|database|scripts\/(?:agents|backend|security)|docs\/operations)(?:\/|$)/,
  /(?:^|\/)(?:security|auth|identity|family|families|sync|uploads|photos|media|dto|migration|sqldelight|schemas|installer)(?:\/|$)/,
  /(?:^|\/)(?:recetasdatabase\.|tokenvault\.|[^/]*dtos?\.|[^/]*(?:controller|request|response)\.java$)/,
  /(?:^|\/)(?:pom\.xml|[^/]*\.gradle(?:\.kts)?|gradlew(?:\.bat)?|gradle(?:\/|\.)|libs\.versions\.toml|build-installer\.ps1)/,
  /(?:^|\/)application[^/]*\.(?:ya?ml|properties)$|\.(?:sql|sq|sqm|iss|nsi|jks|keystore)$/,
];

export function isHighRiskPath(file) {
  const normalized = file.replaceAll("\\", "/").replace(/^\/+/, "").toLowerCase();
  return highRisk.some((pattern) => pattern.test(normalized));
}
