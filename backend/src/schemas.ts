import { z } from "zod";

/* ----------------------------- Requests from the app ----------------------------- */

const lang = z.enum(["en", "pl"]).default("en");
const level = z.enum(["PRIMARY", "MIDDLE_SCHOOL", "HIGH_SCHOOL", "UNIVERSITY", "OTHER"]).default("HIGH_SCHOOL");
const ageBand = z.enum(["UNDER_13", "13_15", "16_17", "ADULT", "UNKNOWN"]).default("UNKNOWN");
const shortText = (max: number) => z.string().trim().max(max);
/** Extracted text of the student's material (OCR/PDF text happens on the device). */
const material = z.string().max(60_000).nullish().transform((v) => v ?? undefined);
const concepts = z.array(shortText(120)).max(12).default([]);

export const QuizRequest = z.object({
  topic: shortText(200).min(1),
  subject: shortText(80).default(""),
  difficulty: z.enum(["EASY", "MEDIUM", "HARD"]).default("MEDIUM"),
  count: z.number().int().min(1).max(20).default(10),
  level,
  lang,
  ageBand,
  types: z.array(z.enum(["MULTIPLE_CHOICE", "SHORT_ANSWER"])).min(1).default(["MULTIPLE_CHOICE", "SHORT_ANSWER"]),
  material,
  focusConcepts: concepts,
  avoidPrompts: z.array(shortText(400)).max(60).default([]),
});
export type QuizRequest = z.infer<typeof QuizRequest>;

export const FlashcardRequest = z.object({
  topic: shortText(200).default(""),
  subject: shortText(80).default(""),
  count: z.number().int().min(1).max(40).default(15),
  level,
  lang,
  ageBand,
  material,
  focusConcepts: concepts,
}).refine((r) => r.topic.length > 0 || (r.material?.length ?? 0) > 0 || r.focusConcepts.length > 0, {
  message: "Provide a topic, notes or concepts.",
});
export type FlashcardRequest = z.infer<typeof FlashcardRequest>;

export const PanicRequest = z.object({
  topic: shortText(200).min(1),
  subject: shortText(80).default(""),
  minutes: z.union([z.literal(5), z.literal(10), z.literal(15), z.literal(30)]),
  level,
  lang,
  ageBand,
  material,
  focusConcepts: concepts,
});
export type PanicRequest = z.infer<typeof PanicRequest>;

export const GradeRequest = z.object({
  question: shortText(1000).min(1),
  expectedAnswer: shortText(500).min(1),
  acceptableAnswers: z.array(shortText(500)).max(20).default([]),
  studentAnswer: shortText(1000),
  lang,
});
export type GradeRequest = z.infer<typeof GradeRequest>;

export const LearnerProfile = z.object({
  weakConcepts: z.array(z.object({
    concept: shortText(120), subject: shortText(80).default(""),
    attempts: z.number().int().min(0).max(100000), correct: z.number().int().min(0).max(100000),
  })).max(12).default([]),
  difficultFlashcards: z.array(shortText(120)).max(12).default([]),
}).nullable().optional();

export const TeacherRequest = z.object({
  messages: z.array(z.object({ role: z.enum(["user", "teacher"]), text: shortText(4000) })).min(1).max(30),
  subject: shortText(80).default(""),
  teacherName: shortText(40).default(""),
  level,
  lang,
  ageBand,
  mode: z.enum(["text", "voice", "video"]).default("text"),
  learnerProfile: LearnerProfile,
});
export type TeacherRequest = z.infer<typeof TeacherRequest>;

export const ReportRequest = z.object({
  itemType: z.enum(["question", "flashcard"]),
  item: z.object({
    prompt: shortText(1000),
    options: z.array(shortText(300)).max(6).default([]),
    answer: shortText(500),
    explanation: shortText(2000).default(""),
  }),
  reason: shortText(500).default(""),
  lang,
});
export type ReportRequest = z.infer<typeof ReportRequest>;

export const TtsRequest = z.object({
  text: shortText(1500).min(1),
  lang,
  persona: z.enum(["anna", "sarah"]).default("anna"),
});
export type TtsRequest = z.infer<typeof TtsRequest>;

export const VideoSessionRequest = z.object({
  subject: shortText(80).default(""),
  quality: z.enum(["high", "low"]).default("high"),
});

/* ----------------------------- Model outputs (strict) ----------------------------- */

export const GeneratedQuestion = z.object({
  type: z.enum(["multiple_choice", "short_answer"]),
  prompt: z.string().min(8).max(600),
  options: z.array(z.string().min(1).max(200)).max(5).default([]),
  correctIndex: z.number().int().min(-1).max(4).default(-1),
  answer: z.string().min(1).max(300),
  acceptableAnswers: z.array(z.string().max(300)).max(10).default([]),
  numericAnswer: z.number().finite().nullable().default(null),
  tolerance: z.number().finite().positive().nullable().default(null),
  calculation: z.string().max(300).nullable().default(null),
  explanation: z.string().min(1).max(800),
  concept: z.string().min(1).max(120),
  sourceQuote: z.string().max(600).nullable().default(null),
});
export type GeneratedQuestion = z.infer<typeof GeneratedQuestion>;

export const QuizOutput = z.object({
  title: z.string().min(1).max(120),
  questions: z.array(GeneratedQuestion).min(1).max(25),
});

export const FlashcardOutput = z.object({
  title: z.string().min(1).max(120),
  cards: z.array(z.object({
    front: z.string().min(1).max(160),
    back: z.string().min(1).max(320),
    concept: z.string().min(1).max(120),
    sourceQuote: z.string().max(600).nullable().default(null),
  })).min(1).max(45),
});

const panicItem = z.object({ title: z.string().min(1).max(120), body: z.string().min(1).max(600) });
export const PanicOutput = z.object({
  title: z.string().min(1).max(120),
  theory: z.array(panicItem).max(6),
  definitions: z.array(panicItem).max(10),
  formulas: z.array(panicItem).max(8),
  commonMistakes: z.array(panicItem).max(6),
  keyFacts: z.array(panicItem).max(10),
  finalQuestion: GeneratedQuestion,
});

export const VerifyOutput = z.object({
  verdicts: z.array(z.object({
    index: z.number().int().min(0),
    status: z.enum(["ok", "wrong_answer", "ambiguous", "unsupported", "unsafe"]),
    reason: z.string().max(400).default(""),
  })),
});

export const StatementVerifyOutput = z.object({
  verdicts: z.array(z.object({
    index: z.number().int().min(0),
    status: z.enum(["ok", "incorrect", "uncertain"]),
    reason: z.string().max(400).default(""),
  })),
});

export const GradeOutput = z.object({
  verdict: z.enum(["correct", "partially_correct", "incorrect"]),
  feedback: z.string().max(500),
});

export const ReportOutput = z.object({
  confirmedError: z.boolean(),
  explanation: z.string().max(800),
  corrected: z.object({
    answer: z.string().max(300),
    correctIndex: z.number().int().min(-1).max(5).default(-1),
    explanation: z.string().max(800),
  }).nullable().default(null),
});

export const TeacherOutput = z.object({ reply: z.string().min(1).max(4000) });

export const ModerationOutput = z.object({
  category: z.enum(["safe", "self_harm", "sexual", "violence", "hate", "dangerous", "personal_data"]),
});
