import { applicationDefault } from 'firebase-admin/app';
import {
  performProviderJsonPost,
  ProviderError,
  type AiProvider,
  type FetchLike,
  type ProviderGenerateRequest,
  type ProviderGenerateResult
} from '../types.js';

export interface VertexAiProviderOptions {
  projectId?: string | undefined;
  location?: string | undefined;
  model?: string | undefined;
  enabled?: boolean | undefined;
  getAccessToken?: (() => Promise<string>) | undefined;
  fetchImpl?: FetchLike | undefined;
}

interface VertexGeminiResponse {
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

/**
 * AiProvider backed by Vertex AI Gemini (`aiplatform.googleapis.com`) using ADC.
 */
export class VertexAiProvider implements AiProvider {
  readonly name = 'vertex' as const;
  private readonly projectId: string | undefined;
  private readonly location: string;
  private readonly model: string;
  private readonly enabled: boolean;
  private readonly fetchImpl: FetchLike;
  private readonly customGetAccessToken: (() => Promise<string>) | undefined;
  private cachedToken: { token: string; expiresAtMs: number } | null = null;

  constructor(options: VertexAiProviderOptions = {}) {
    this.projectId = options.projectId?.trim() || undefined;
    this.location = options.location?.trim() || 'europe-west1';
    this.model = options.model?.trim() || 'gemini-2.5-flash-lite';
    this.enabled = options.enabled ?? true;
    this.customGetAccessToken = options.getAccessToken;
    this.fetchImpl = options.fetchImpl ?? fetch;
  }

  isConfigured(): boolean {
    return Boolean(this.projectId);
  }

  isEnabled(): boolean {
    return this.enabled;
  }

  private async resolveAccessToken(): Promise<string> {
    if (this.customGetAccessToken) {
      return this.customGetAccessToken();
    }

    const nowMs = Date.now();
    if (this.cachedToken && nowMs < this.cachedToken.expiresAtMs - 60_000) {
      return this.cachedToken.token;
    }

    const tokenObj = await applicationDefault().getAccessToken();
    if (!tokenObj.access_token) {
      throw new Error('ADC returned an empty access token');
    }
    const expiresInMs = Math.max(60, tokenObj.expires_in ?? 3600) * 1000;
    this.cachedToken = {
      token: tokenObj.access_token,
      expiresAtMs: nowMs + expiresInMs
    };
    return tokenObj.access_token;
  }

  private buildEndpointUrl(): string {
    const project = encodeURIComponent(this.projectId!);
    const loc = encodeURIComponent(this.location);
    const model = encodeURIComponent(this.model);
    if (this.location === 'global') {
      return `https://aiplatform.googleapis.com/v1/projects/${project}/locations/global/publishers/google/models/${model}:generateContent`;
    }
    return `https://${loc}-aiplatform.googleapis.com/v1/projects/${project}/locations/${loc}/publishers/google/models/${model}:generateContent`;
  }

  async generate(request: ProviderGenerateRequest, signal: AbortSignal): Promise<ProviderGenerateResult> {
    if (!this.projectId) {
      throw new ProviderError('vertex', 'NOT_CONFIGURED', 'Vertex AI project ID is not configured', {
        retryable: false
      });
    }

    const startMs = Date.now();
    let accessToken: string;
    try {
      accessToken = await this.resolveAccessToken();
    } catch (error) {
      throw new ProviderError('vertex', 'AUTH_ERROR', 'Failed to obtain Vertex AI ADC access token', {
        retryable: true,
        cause: error
      });
    }

    const url = this.buildEndpointUrl();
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

    const data = await performProviderJsonPost<VertexGeminiResponse>(
      'vertex',
      url,
      { Authorization: `Bearer ${accessToken}` },
      payload,
      signal,
      this.fetchImpl
    );

    if (data.promptFeedback?.blockReason) {
      throw new ProviderError('vertex', 'SAFETY_REFUSAL', 'Vertex AI blocked prompt for safety', {
        statusCode: 200,
        retryable: false,
        isValidationOrSafetyRefusal: true
      });
    }

    const candidate = data.candidates?.[0];
    if (candidate?.finishReason === 'SAFETY' || candidate?.finishReason === 'PROHIBITED_CONTENT') {
      throw new ProviderError('vertex', 'SAFETY_REFUSAL', 'Vertex AI blocked response for safety', {
        statusCode: 200,
        retryable: false,
        isValidationOrSafetyRefusal: true
      });
    }

    const text = candidate?.content?.parts?.map((p) => p.text ?? '').join('').trim() ?? '';
    if (!text) {
      throw new ProviderError('vertex', 'UPSTREAM_ERROR', 'Vertex AI returned an empty response', {
        retryable: true
      });
    }

    return {
      text,
      provider: 'vertex',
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
