import {
  performProviderJsonPost,
  ProviderError,
  type AiProvider,
  type FetchLike,
  type ProviderGenerateRequest,
  type ProviderGenerateResult
} from '../types.js';

export interface GeminiProviderOptions {
  apiKey?: string | undefined;
  model?: string | undefined;
  enabled?: boolean | undefined;
  fetchImpl?: FetchLike | undefined;
}

interface GeminiResponse {
  candidates?: Array<{
    content?: { parts?: Array<{ text?: string }> };
    finishReason?: string;
  }>;
  promptFeedback?: { blockReason?: string };
  usageMetadata?: {
    promptTokenCount?: number;
    candidatesTokenCount?: number;
    totalTokenCount?: number;
  };
}

export class GeminiProvider implements AiProvider {
  readonly name = 'gemini' as const;
  private readonly apiKey: string | undefined;
  private readonly model: string;
  private readonly enabled: boolean;
  private readonly fetchImpl: FetchLike;

  constructor(options: GeminiProviderOptions = {}) {
    this.apiKey = options.apiKey?.trim() || undefined;
    this.model = options.model?.trim() || 'gemini-3.5-flash-lite';
    this.enabled = options.enabled ?? true;
    this.fetchImpl = options.fetchImpl ?? fetch;
  }

  isConfigured(): boolean {
    return Boolean(this.apiKey);
  }

  isEnabled(): boolean {
    return this.enabled;
  }

  async generate(request: ProviderGenerateRequest, signal: AbortSignal): Promise<ProviderGenerateResult> {
    if (!this.apiKey) {
      throw new ProviderError('gemini', 'NOT_CONFIGURED', 'Gemini API key is not configured', {
        retryable: false
      });
    }

    const startMs = Date.now();
    const url = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(this.model)}:generateContent`;

    const payload = {
      systemInstruction: {
        parts: [{ text: request.systemPrompt }]
      },
      contents: request.messages.map((m) => ({
        role: m.role === 'assistant' ? 'model' : 'user',
        parts: [{ text: m.content }]
      })),
      generationConfig: {
        temperature: request.temperature ?? 0.5,
        maxOutputTokens: request.maxOutputTokens ?? 280,
        thinkingConfig: {
          thinkingBudget: 0
        }
      }
    };

    const data = await performProviderJsonPost<GeminiResponse>(
      'gemini',
      url,
      { 'x-goog-api-key': this.apiKey },
      payload,
      signal,
      this.fetchImpl
    );

    if (data.promptFeedback?.blockReason) {
      throw new ProviderError('gemini', 'SAFETY_REFUSAL', 'Gemini blocked prompt for safety', {
        statusCode: 200,
        retryable: false,
        isValidationOrSafetyRefusal: true
      });
    }

    const candidate = data.candidates?.[0];
    if (candidate?.finishReason === 'SAFETY' || candidate?.finishReason === 'PROHIBITED_CONTENT') {
      throw new ProviderError('gemini', 'SAFETY_REFUSAL', 'Gemini blocked response for safety', {
        statusCode: 200,
        retryable: false,
        isValidationOrSafetyRefusal: true
      });
    }

    const text = candidate?.content?.parts?.map((p) => p.text ?? '').join('').trim() ?? '';
    if (!text) {
      throw new ProviderError('gemini', 'UPSTREAM_ERROR', 'Gemini returned an empty response', {
        retryable: true
      });
    }

    return {
      text,
      provider: 'gemini',
      model: this.model,
      latencyMs: Date.now() - startMs,
      usage: {
        promptTokens: data.usageMetadata?.promptTokenCount ?? 0,
        completionTokens: data.usageMetadata?.candidatesTokenCount ?? 0,
        totalTokens: data.usageMetadata?.totalTokenCount ?? 0
      }
    };
  }
}
