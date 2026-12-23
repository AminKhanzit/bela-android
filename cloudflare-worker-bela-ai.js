/**
 * Bela AI Backend Proxy — Cloudflare Worker (Free Tier: 100,000 req/day)
 *
 * Security:
 *  - Keeps your Gemini API key strictly inside Cloudflare Worker Secrets (`GEMINI_API_KEY`).
 *  - Users NEVER enter an API key in the Bela Android app.
 *  - Rate-limits per IP (default: 20 req / min) & caps prompt length to prevent abuse.
 *
 * Deploy in 2 minutes:
 *  1. Sign in to https://dash.cloudflare.com -> Workers & Pages -> Create Worker.
 *  2. Paste this code and click Deploy.
 *  3. Settings -> Variables and Secrets -> Add Secret: GEMINI_API_KEY = <your AI Studio key>.
 *  4. Copy your Worker URL (e.g. https://bela-ai.yourname.workers.dev) into Bela's AI_PROXY_URL.
 */

const MAX_PROMPT_LEN = 600;
const RATE_LIMIT_WINDOW_MS = 60_000;
const RATE_LIMIT_MAX = 20;
const ipHits = new Map();

function corsHeaders(origin) {
  return {
    'Access-Control-Allow-Origin': origin || '*',
    'Access-Control-Allow-Methods': 'POST, OPTIONS',
    'Access-Control-Allow-Headers': 'Content-Type, X-Bela-App',
    'Content-Type': 'application/json; charset=utf-8',
  };
}

function isRateLimited(ip) {
  const now = Date.now();
  const rec = ipHits.get(ip);
  if (!rec || now - rec.start > RATE_LIMIT_WINDOW_MS) {
    ipHits.set(ip, { start: now, count: 1 });
    return false;
  }
  rec.count += 1;
  return rec.count > RATE_LIMIT_MAX;
}

export default {
  async fetch(request, env) {
    const origin = request.headers.get('Origin') || '*';
    if (request.method === 'OPTIONS') {
      return new Response(null, { status: 204, headers: corsHeaders(origin) });
    }
    if (request.method !== 'POST') {
      return new Response(JSON.stringify({ error: 'Method not allowed' }), {
        status: 405,
        headers: corsHeaders(origin),
      });
    }

    const ip = request.headers.get('CF-Connecting-IP') || 'unknown';
    if (isRateLimited(ip)) {
      return new Response(JSON.stringify({ error: 'Rate limit exceeded. Please wait a minute.' }), {
        status: 429,
        headers: corsHeaders(origin),
      });
    }

    if (!env.GEMINI_API_KEY) {
      return new Response(JSON.stringify({ error: 'Server AI key not configured' }), {
        status: 500,
        headers: corsHeaders(origin),
      });
    }

    let body;
    try {
      body = await request.json();
    } catch {
      return new Response(JSON.stringify({ error: 'Invalid JSON body' }), {
        status: 400,
        headers: corsHeaders(origin),
      });
    }

    const prompt = String(body.prompt || '').trim().slice(0, MAX_PROMPT_LEN);
    const context = String(body.context || '').trim().slice(0, 1200);
    if (!prompt) {
      return new Response(JSON.stringify({ error: 'Empty prompt' }), {
        status: 400,
        headers: corsHeaders(origin),
      });
    }

    const systemInstruction =
      'You are Bela AI, a concise, practical personal rhythm assistant inside the Bela Android app. ' +
      'Help the user with alarms, Bangla/Banglish/English scheduling, morning briefings, weather tips, ' +
      'Namaz times, bridge holidays, tour itineraries, and daily habits. Keep answers crisp and actionable.';

    try {
      const apiUrl = `https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=${encodeURIComponent(env.GEMINI_API_KEY)}`;
      const upstream = await fetch(apiUrl, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          contents: [
            {
              parts: [{ text: `${systemInstruction}\n\nApp context: ${context}\n\nUser: ${prompt}` }],
            },
          ],
          generationConfig: {
            maxOutputTokens: 350,
            temperature: 0.6,
          },
        }),
      });

      if (!upstream.ok) {
        return new Response(JSON.stringify({ error: `Upstream AI error (${upstream.status})` }), {
          status: 502,
          headers: corsHeaders(origin),
        });
      }

      const data = await upstream.json();
      const reply = data?.candidates?.[0]?.content?.parts?.[0]?.text || 'Sorry, I could not generate a reply right now.';
      return new Response(JSON.stringify({ reply }), {
        status: 200,
        headers: corsHeaders(origin),
      });
    } catch {
      return new Response(JSON.stringify({ error: 'Failed to reach AI service' }), {
        status: 502,
        headers: corsHeaders(origin),
      });
    }
  },
};
