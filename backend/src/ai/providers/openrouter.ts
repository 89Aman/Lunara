import {
  performProviderJsonPost,
  ProviderError,
  type AiProvider,
  type FetchLike,
  type ProviderGenerateRequest,
  type ProviderGenerateResult
} from '../types.js';

export interface OpenRouterProviderOptions {
  apiKey?: string | undefined;
  model?: string | undefined;
  enabled?: boolean | undefined;
  fetchImpl?: FetchLike | undefined;
}

interface OpenAiChatResponse {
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

export class OpenRouterProvider implements AiProvider {
  readonly name = 'openrouter' as const;
  private readonly apiKey: string | undefined;
  private readonly model: string;
  private readonly enabled: boolean;
  private readonly fetchImpl: FetchLike;

  constructor(options: OpenRouterProviderOptions = {}) {
    this.apiKey = options.apiKey?.trim() || undefined;
    this.model = options.model?.trim() || 'meta-llama/llama-3.3-70b-instruct:free';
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
      throw new ProviderError('openrouter', 'NOT_CONFIGURED', 'OpenRouter API key is not configured', {
        retryable: false
      });
    }

    const startMs = Date.now();
    const data = await performProviderJsonPost<OpenAiChatResponse>(
      'openrouter',
      'https://openrouter.ai/api/v1/chat/completions',
      {
        Authorization: `Bearer ${this.apiKey}`,
        'X-Title': 'Lunara'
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
      throw new ProviderError('openrouter', 'SAFETY_REFUSAL', 'OpenRouter content filter triggered', {
        statusCode: 200,
        retryable: false,
        isValidationOrSafetyRefusal: true
      });
    }

    const text = choice?.message?.content?.trim() ?? '';
    if (!text) {
      throw new ProviderError('openrouter', 'UPSTREAM_ERROR', 'OpenRouter returned an empty response', {
        retryable: true
      });
    }

    return {
      text,
      provider: 'openrouter',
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
