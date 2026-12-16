/** Runtime configuration. Secrets come from the platform's secret store, never from the app. */
export interface Env {
  GROQ_API_KEY?: string;
  GROQ_BASE_URL?: string;
  GENERATION_MODEL?: string;
  VERIFIER_MODEL?: string;
  FAST_MODEL?: string;
  MODERATION_MODEL?: string;

  /** Hard daily spend ceiling across all users, in USD. Requests are refused once reached. */
  DAILY_BUDGET_USD?: string;
  /** Prices used for budget accounting, USD per 1M tokens: "in,out". Must match the provider's current price list. */
  PRICE_GENERATION?: string;
  PRICE_VERIFIER?: string;
  PRICE_FAST?: string;

  /** Secret. Azure Speech key for natural teacher voices (Pro/Ultra). Optional: without it the app uses the phone's voice. */
  AZURE_SPEECH_KEY?: string;
  /** Azure Speech region, e.g. "westeurope". */
  AZURE_SPEECH_REGION?: string;
  /** Secret. Google Cloud API key restricted to the Text-to-Speech API. Some projects refuse API keys for this API; then use the service account below. */
  GOOGLE_API_KEY?: string;
  /** Secret. Service-account key JSON (from the same Google Cloud project) for Text-to-Speech. Preferred over GOOGLE_API_KEY and Azure. */
  GOOGLE_TTS_SERVICE_ACCOUNT_JSON?: string;
  /** Most characters spoken per calendar month across all users. Default 900000 keeps Google's Chirp 3: HD inside its free monthly allowance. */
  TTS_MONTHLY_CHAR_BUDGET?: string;
  /** Most characters spoken by the natural voice per day across all users (cost guard). Default 60000. */
  TTS_DAILY_CHAR_BUDGET?: string;

  SIMLI_API_KEY?: string;
  SIMLI_BASE_URL?: string;
  /** Comma-separated "subject:faceId" pairs, e.g. "math:abc,biology:def,default:xyz". */
  SIMLI_FACES?: string;
  /** Free 5-minute video lessons started per day across all users. Default 0 = off (Simli minutes cost money). */
  VIDEO_TRIAL_DAILY_CAP?: string;

  /** Google Play subscription verification. */
  PLAY_PACKAGE_NAME?: string;
  PLAY_SERVICE_ACCOUNT_JSON?: string;

  /** Secret. Comma-separated app identifiers (shown in the app's Settings) that get Ultra for free, for testing. */
  TESTER_IDS?: string;

  /** Firebase project id (not a secret). When set, the server checks the app's sign-in token and counts usage per account. */
  FIREBASE_PROJECT_ID?: string;
  /** "true" = refuse requests without a valid sign-in (turn on once every app version in use has sign-in). */
  REQUIRE_SIGN_IN?: string;

  /** "production" disables developer overrides. */
  ENVIRONMENT?: string;
  /** Development only: treat every request as this plan. Ignored in production. */
  DEV_PLAN_OVERRIDE?: string;

  /** Optional Cloudflare KV namespace for counters, cache and reports. */
  RECALL_KV?: KVNamespaceLike;
}

export interface KVNamespaceLike {
  get(key: string): Promise<string | null>;
  put(key: string, value: string, options?: { expirationTtl?: number }): Promise<void>;
  delete?(key: string): Promise<void>;
}

export interface Config {
  groqKey: string | null;
  groqBaseUrl: string;
  generationModel: string;
  verifierModel: string;
  fastModel: string;
  moderationModel: string | null;
  dailyBudgetUsd: number;
  prices: Record<string, { input: number; output: number }>;
  azureSpeechKey: string | null;
  azureSpeechRegion: string;
  ttsDailyCharBudget: number;
  googleTtsKey: string | null;
  googleTtsServiceAccount: string | null;
  ttsMonthlyCharBudget: number;
  simliKey: string | null;
  simliBaseUrl: string;
  simliFaces: Record<string, string>;
  videoTrialDailyCap: number;
  playPackage: string | null;
  playServiceAccount: string | null;
  production: boolean;
  devPlanOverride: string | null;
  testerIds: Set<string>;
  firebaseProjectId: string | null;
  requireSignIn: boolean;
}

function trialCap(raw: string | undefined) {
  const n = Number(raw ?? "0");
  return Number.isFinite(n) ? Math.max(0, Math.floor(n)) : 0;
}

function parsePrice(raw: string | undefined, fallback: [number, number]) {
  const parts = (raw ?? "").split(",").map((s) => Number(s.trim()));
  const ok = parts.length === 2 && parts.every((n) => Number.isFinite(n) && n >= 0);
  return ok ? { input: parts[0]!, output: parts[1]! } : { input: fallback[0], output: fallback[1] };
}

export function loadConfig(env: Env): Config {
  const generationModel = env.GENERATION_MODEL || "openai/gpt-oss-120b";
  const verifierModel = env.VERIFIER_MODEL || "openai/gpt-oss-20b";
  const fastModel = env.FAST_MODEL || "openai/gpt-oss-20b";
  // Conservative defaults ABOVE the most recent observed Groq list prices so the budget guard errs
  // on the safe side. Override with the provider's current prices before launch.
  const prices: Config["prices"] = {
    [generationModel]: parsePrice(env.PRICE_GENERATION, [0.4, 0.8]),
    [verifierModel]: parsePrice(env.PRICE_VERIFIER, [0.2, 0.4]),
  };
  prices[fastModel] ??= parsePrice(env.PRICE_FAST, [0.2, 0.4]);
  const faces: Record<string, string> = {};
  for (const pair of (env.SIMLI_FACES ?? "").split(",")) {
    const [k, v] = pair.split(":").map((s) => s.trim());
    if (k && v) faces[k.toLowerCase()] = v;
  }
  const production = (env.ENVIRONMENT ?? "production") === "production";
  return {
    groqKey: env.GROQ_API_KEY || null,
    groqBaseUrl: env.GROQ_BASE_URL || "https://api.groq.com/openai/v1",
    generationModel,
    verifierModel,
    fastModel,
    moderationModel: env.MODERATION_MODEL || null,
    dailyBudgetUsd: Number(env.DAILY_BUDGET_USD ?? "5") || 5,
    prices,
    azureSpeechKey: env.AZURE_SPEECH_KEY || null,
    azureSpeechRegion: (env.AZURE_SPEECH_REGION || "westeurope").replace(/[^a-z0-9]/gi, ""),
    ttsDailyCharBudget: Math.max(0, Math.floor(Number(env.TTS_DAILY_CHAR_BUDGET ?? "60000"))) || 0,
    googleTtsKey: env.GOOGLE_API_KEY || null,
    googleTtsServiceAccount: env.GOOGLE_TTS_SERVICE_ACCOUNT_JSON || null,
    ttsMonthlyCharBudget: Math.max(0, Math.floor(Number(env.TTS_MONTHLY_CHAR_BUDGET ?? "900000"))) || 0,
    simliKey: env.SIMLI_API_KEY || null,
    simliBaseUrl: env.SIMLI_BASE_URL || "https://api.simli.ai",
    simliFaces: faces,
    videoTrialDailyCap: trialCap(env.VIDEO_TRIAL_DAILY_CAP),
    playPackage: env.PLAY_PACKAGE_NAME || null,
    playServiceAccount: env.PLAY_SERVICE_ACCOUNT_JSON || null,
    production,
    devPlanOverride: production ? null : env.DEV_PLAN_OVERRIDE || null,
    testerIds: new Set((env.TESTER_IDS ?? "").split(",").map((s) => s.trim().toLowerCase()).filter(Boolean)),
    firebaseProjectId: (env.FIREBASE_PROJECT_ID ?? "").trim() || null,
    requireSignIn: (env.REQUIRE_SIGN_IN ?? "").trim().toLowerCase() === "true",
  };
}
