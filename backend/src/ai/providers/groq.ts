import {
  performProviderJsonPost,
  ProviderError,
  type AiProvider,
  type FetchLike,
  type ProviderGenerateRequest,
  type ProviderGenerateResult
} from '../types.js';

export interface GroqProviderOptions {
  apiKey?: string | undefined;
  model?: string | undefined;
  enabled?: boolean | undefined;
  fetchImpl?: FetchLike | undefined;
}

interface GroqChatResponse {
  choices?: Array<{
    message?: { content?: string };
    finish_reason?: string;
  }>;
  usage?: {
    prompt_tokens?: number;
    completion_tokens?: number;
    total_tokens?: number;
  };
}

export class GroqProvider implements AiProvider {
  readonly name = 'groq' as const;
  private readonly apiKey: string | undefined;
  private readonly model: string;
  private readonly enabled: boolean;
  private readonly fetchImpl: FetchLike;

  constructor(options: GroqProviderOptions = {}) {
    this.apiKey = options.apiKey?.trim() || undefined;
    this.model = options.model?.trim() || 'llama-3.3-70b-versatile';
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
      throw new ProviderError('groq', 'NOT_CONFIGURED', 'Groq API key is not configured', {
        retryable: false
      });
    }

    const startMs = Date.now();
    const data = await performProviderJsonPost<GroqChatResponse>(
      'groq',
      'https://api.groq.com/openai/v1/chat/completions',
      {
        Authorization: `Bearer ${this.apiKey}`
      },
      {
        model: this.model,
        temperature: request.temperature ?? 0.5,
        max_tokens: request.maxOutputTokens ?? 450,
        messages: [
          { role: 'system', content: request.systemPrompt },
          ...request.messages
        ]
      },
      signal,
      this.fetchImpl
    );

    const choice = data.choices?.[0];
    if (choice?.finish_reason === 'content_filter') {
      throw new ProviderError('groq', 'SAFETY_REFUSAL', 'Groq content filter triggered', {
        statusCode: 200,
        retryable: false,
        isValidationOrSafetyRefusal: true
      });
    }

    const text = choice?.message?.content?.trim() ?? '';
    if (!text) {
      throw new ProviderError('groq', 'UPSTREAM_ERROR', 'Groq returned an empty response', {
        retryable: true
      });
    }

    return {
      text,
      provider: 'groq',
      model: this.model,
      latencyMs: Date.now() - startMs,
      usage: {
        promptTokens: data.usage?.prompt_tokens ?? 0,
        completionTokens: data.usage?.completion_tokens ?? 0,
        totalTokens: data.usage?.total_tokens ?? 0
      }
    };
  }
}
