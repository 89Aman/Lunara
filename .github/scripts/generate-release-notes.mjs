#!/usr/bin/env node
/**
 * Generates plain-English GitHub Release notes using an AI provider:
 * 1. Gemini API (when GEMINI_API_KEY is set)
 * 2. GitHub Models (when GITHUB_TOKEN is set — free & built into GitHub Actions)
 * 3. Clean deterministic fallback from commit messages if AI is unavailable
 *
 * Zero external npm dependencies; requires Node.js >= 22.
 */

import { execFileSync } from 'node:child_process';
import { writeFileSync } from 'node:fs';

const MAX_CONTEXT_CHARS = 4000;
const REQUEST_TIMEOUT_MS = 15_000;

function runGit(args) {
  try {
    return execFileSync('git', args, {
      encoding: 'utf8',
      stdio: ['ignore', 'pipe', 'ignore']
    }).trim();
  } catch {
    return '';
  }
}

function getPreviousTag() {
  const tag = runGit(['describe', '--tags', '--abbrev=0', 'HEAD^']);
  if (tag) return tag;
  return runGit(['describe', '--tags', '--abbrev=0']);
}

function collectGitContext() {
  const prevTag = getPreviousTag();
  const range = prevTag ? `${prevTag}..HEAD` : '-n 5';
  const logArgs = prevTag
    ? ['log', range, '--pretty=format:- %s']
    : ['log', '-n', '5', '--pretty=format:- %s'];

  const commits = runGit(logArgs);
  const diffStat = prevTag
    ? runGit(['diff', '--stat', `${prevTag}..HEAD`])
    : runGit(['show', '--stat', '--format=', 'HEAD']);

  const combined = [
    prevTag ? `Changes since ${prevTag}:` : 'Recent commits:',
    commits || '- Maintenance update',
    '',
    'Files changed summary:',
    diffStat || '(no diff summary)'
  ].join('\n');

  return {
    prevTag,
    commits: commits || '- Maintenance update',
    context: combined.slice(0, MAX_CONTEXT_CHARS)
  };
}

function buildPrompt(tag, context) {
  return [
    `You write release notes for Lunara, a private women's cycle tracker and wellness Android app.`,
    `Rewrite the following git changes for release ${tag} into clear, warm, simple English for everyday users.`,
    `Rules:`,
    `- Use 3 to 6 short bullet points grouped under "## What's New" and (only if needed) "## Fixes & Improvements".`,
    `- Use simple words and active voice. Keep each bullet under 18 words.`,
    `- Never mention file names, code symbols, commit hashes, Gradle, TypeScript, or internal tools.`,
    `- Do not invent features that are not in the changes below.`,
    `- Return Markdown only, with no greeting or extra commentary.`,
    ``,
    context
  ].join('\n');
}

async function generateWithGemini(prompt, apiKey) {
  const model = process.env.GEMINI_MODEL || 'gemini-2.5-flash-lite';
  const url = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(model)}:generateContent?key=${encodeURIComponent(apiKey)}`;

  const response = await fetch(url, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      contents: [{ role: 'user', parts: [{ text: prompt }] }],
      generationConfig: {
        temperature: 0.3,
        maxOutputTokens: 320
      }
    }),
    signal: AbortSignal.timeout(REQUEST_TIMEOUT_MS)
  });

  if (!response.ok) {
    throw new Error(`Gemini HTTP ${response.status}`);
  }

  const data = await response.json();
  const text = data?.candidates?.[0]?.content?.parts?.[0]?.text?.trim();
  if (!text) throw new Error('Gemini returned empty text');
  return text;
}

async function generateWithGitHubModels(prompt, token) {
  const model = process.env.AI_MODEL || 'openai/gpt-4o-mini';
  const baseUrl = process.env.AI_BASE_URL || 'https://models.github.ai/inference';
  const url = `${baseUrl.replace(/\/+$/, '')}/chat/completions`;

  const response = await fetch(url, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      Authorization: `Bearer ${token}`
    },
    body: JSON.stringify({
      model,
      temperature: 0.3,
      max_tokens: 320,
      messages: [
        {
          role: 'system',
          content: 'You write concise, plain-English Android app release notes for everyday users.'
        },
        { role: 'user', content: prompt }
      ]
    }),
    signal: AbortSignal.timeout(REQUEST_TIMEOUT_MS)
  });

  if (!response.ok) {
    throw new Error(`GitHub Models HTTP ${response.status}`);
  }

  const data = await response.json();
  const text = data?.choices?.[0]?.message?.content?.trim();
  if (!text) throw new Error('GitHub Models returned empty text');
  return text;
}

function buildFallbackNotes(commits) {
  const cleaned = commits
    .split('\n')
    .map((line) => line.replace(/^- /, '').trim())
    .filter(Boolean)
    .slice(0, 6)
    .map((line) => `- ${line}`);

  return [
    "## What's New",
    ...(cleaned.length > 0 ? cleaned : ['- General improvements and stability updates.'])
  ].join('\n');
}

async function main() {
  const args = process.argv.slice(2);
  const dryRun = args.includes('--dry-run');
  const outIdx = args.indexOf('--out');
  const outPath = outIdx >= 0 ? args[outIdx + 1] : null;
  const tagIdx = args.indexOf('--tag');
  const tag = (tagIdx >= 0 ? args[tagIdx + 1] : null) || process.env.RELEASE_TAG || 'latest';

  const { commits, context } = collectGitContext();
  const prompt = buildPrompt(tag, context);

  let notes = null;
  let provider = 'fallback';

  if (!dryRun) {
    const geminiKey = process.env.GEMINI_API_KEY?.trim();
    const githubToken = process.env.GITHUB_TOKEN?.trim();

    if (geminiKey) {
      try {
        notes = await generateWithGemini(prompt, geminiKey);
        provider = 'gemini';
      } catch (err) {
        console.error(`[release-notes] Gemini failed (${err.message}); trying fallback.`);
      }
    }

    if (!notes && githubToken) {
      try {
        notes = await generateWithGitHubModels(prompt, githubToken);
        provider = 'github-models';
      } catch (err) {
        console.error(`[release-notes] GitHub Models failed (${err.message}); using commit fallback.`);
      }
    }
  }

  if (!notes) {
    notes = buildFallbackNotes(commits);
  }

  const finalNotes = `${notes.trim()}\n`;

  if (outPath) {
    writeFileSync(outPath, finalNotes, 'utf8');
    console.log(`[release-notes] Wrote release notes (${provider}) to ${outPath}`);
  } else {
    process.stdout.write(finalNotes);
    if (dryRun) {
      console.error(`[release-notes] Dry run completed using ${provider}.`);
    }
  }
}

main().catch((err) => {
  console.error(`[release-notes] Fatal error: ${err.message}`);
  process.exit(1);
});
