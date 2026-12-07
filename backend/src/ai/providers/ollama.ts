import {
  performProviderJsonPost,
  ProviderError,
  type AiProvider,
  type FetchLike,
  type ProviderGenerateRequest,
  type ProviderGenerateResult
} from '../types.js';

export interface OllamaProviderOptions {
  baseUrl?: string | undefined;
  apiKey?: string | undefined;
  model?: string | undefined;
  enabled?: boolean | undefined;
  fetchImpl?: FetchLike | undefined;
}

interface OllamaChatResponse {
  message?: { content?: string };
  prompt_eval_count?: number;
  eval_count?: number;
}

export class OllamaProvider implements AiProvider {
  readonly name = 'ollama' as const;
  private readonly baseUrl: string | undefined;
  private readonly apiKey: string | undefined;
  private readonly model: string;
  private readonly enabled: boolean;
  private readonly fetchImpl: FetchLike;

  constructor(options: OllamaProviderOptions = {}) {
    const trimmedKey = options.apiKey?.trim();
    const trimmedUrl = options.baseUrl?.trim().replace(/\/+$/, '');
    this.apiKey = trimmedKey || undefined;
    this.baseUrl = trimmedUrl || (this.apiKey ? 'https://ollama.com' : undefined);
    this.model = options.model?.trim() || 'glm-5.3-flash:cloud';
    // Disabled unless AI_OLLAMA_BASE_URL or AI_OLLAMA_API_KEY is explicitly configured.
    this.enabled = (options.enabled ?? true) && Boolean(this.baseUrl);
    this.fetchImpl = options.fetchImpl ?? fetch;
  }

  isConfigured(): boolean {
    return Boolean(this.baseUrl);
  }

  isEnabled(): boolean {
    return this.enabled;
  }

  async generate(request: ProviderGenerateRequest, signal: AbortSignal): Promise<ProviderGenerateResult> {
    if (!this.baseUrl) {
      throw new ProviderError('ollama', 'NOT_CONFIGURED', 'Ollama base URL is not configured', {
        retryable: false
      });
    }

    const startMs = Date.now();
    const headers: Record<string, string> = this.apiKey
      ? { Authorization: `Bearer ${this.apiKey}` }
      : {};
    const data = await performProviderJsonPost<OllamaChatResponse>(
      'ollama',
      `${this.baseUrl}/api/chat`,
      headers,
      {
        model: this.model,
        stream: false,
        options: {
          temperature: request.temperature ?? 0.5,
          num_predict: request.maxOutputTokens ?? 450
        },
        messages: [
          { role: 'system', content: request.systemPrompt },
          ...request.messages
        ]
      },
      signal,
      this.fetchImpl
    );

    const text = data.message?.content?.trim() ?? '';
    if (!text) {
      throw new ProviderError('ollama', 'UPSTREAM_ERROR', 'Ollama returned an empty response', {
        retryable: true
      });
    }

    const promptTokens = data.prompt_eval_count ?? 0;
    const completionTokens = data.eval_count ?? 0;

    return {
      text,
      provider: 'ollama',
      model: this.model,
      latencyMs: Date.now() - startMs,
      usage: {
        promptTokens,
        completionTokens,
        totalTokens: promptTokens + completionTokens
      }
    };
  }
}
