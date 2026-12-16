const highRisk = [
  /^(?:agents|claude|gemini|handoff|macro-prompt-recetas-familia)\.md$/,
  /^(?:\.agents|\.github|infra|database|herztner|hetzner|scripts\/(?:agents|backend|security)|docs\/operations)(?:\/|$)/,
  /(?:^|\/)(?:androidmanifest\.xml|info\.plist|local\.properties|network_security_config\.xml|dockerfile(?:\.[^/]+)?|\.env(?:\.[^/]+)?)$/,
  /\.(?:entitlements|pbxproj|pem|p12|pfx|key|conf)$/,
  /(?:^|\/)(?:security|auth|identity|family|families|sync|uploads|photos|media|dto|migration|sqldelight|schemas|installer|chat|websocket|wireguard)(?:\/|$)/,
  /(?:^|\/)(?:recetasdatabase\.|tokenvault\.|[^/]*dtos?\.|[^/]*(?:controller|request|response|api|dao)\.(?:java|kt)$)/,
  /(?:^|\/)[^/]*(?:token|jwt|keystore|keychain|dpapi|cors|websocket|stomp|wireguard|session|server(?:config|url)|appdatabase)[^/]*\.(?:java|kt|swift)$/,
  /(?:^|\/)(?:pom\.xml|[^/]*\.gradle(?:\.kts)?|gradlew(?:\.bat)?|gradle(?:\/|\.properties$)|libs\.versions\.toml|build-installer\.ps1)/,
  /(?:^|\/)application[^/]*\.(?:ya?ml|properties)$|\.(?:sql|sq|sqm|iss|nsi|jks|keystore)$/,
];

export function isHighRiskPath(file) {
  const normalized = file.replaceAll("\\", "/").replace(/^\/+/, "").toLowerCase();
  if (/^docs\/(?!operations\/).+\.md$/.test(normalized)) return false;
  return highRisk.some((pattern) => pattern.test(normalized));
}
