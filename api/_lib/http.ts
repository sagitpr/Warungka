import type { VercelRequest, VercelResponse } from "@vercel/node";

export function applyCors(res: VercelResponse): void {
  const origin = process.env.ALLOWED_ORIGIN?.trim() || "*";
  res.setHeader("Access-Control-Allow-Origin", origin);
  res.setHeader("Access-Control-Allow-Methods", "GET,POST,OPTIONS");
  res.setHeader("Access-Control-Allow-Headers", "Content-Type,Authorization,Idempotency-Key,X-Signature,X-Callback-Token");
}

export function handlePreflight(req: VercelRequest, res: VercelResponse): boolean {
  applyCors(res);
  if (req.method === "OPTIONS") {
    res.status(204).end();
    return true;
  }
  return false;
}

export function requireMethod(req: VercelRequest, res: VercelResponse, method: "GET" | "POST"): boolean {
  if (req.method !== method) {
    res.setHeader("Allow", method);
    res.status(405).json({ error: `Method ${req.method} not allowed` });
    return false;
  }
  return true;
}

export function readRawBody(req: VercelRequest): string {
  if (typeof req.body === "string") return req.body;
  if (Buffer.isBuffer(req.body)) return req.body.toString("utf8");
  return JSON.stringify(req.body ?? {});
}

export function parseJsonBody<T>(req: VercelRequest): T {
  if (typeof req.body === "string") {
    return JSON.parse(req.body) as T;
  }
  return (req.body ?? {}) as T;
}

export function jsonError(res: VercelResponse, status: number, message: string, details?: string): void {
  res.status(status).json(details ? { error: message, details } : { error: message });
}
