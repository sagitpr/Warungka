import type { VercelRequest, VercelResponse } from "@vercel/node";
import { jsonError } from "./_lib/http.js";
import walletTopup from "./_handlers/wallet_topup.js";
import walletEntry from "./_handlers/wallet_entry.js";
import coinsCheckin from "./_handlers/coins_checkin.js";
import payoutsRequest from "./_handlers/payouts_request.js";
import qrRedeem from "./_handlers/qr_redeem.js";

export default async function handler(req: VercelRequest, res: VercelResponse): Promise<void> {
  const route = String(req.query.route ?? "").trim().toLowerCase();
  switch (route) {
    case "wallet/topup":
      await walletTopup(req, res);
      return;
    case "wallet/entry":
      await walletEntry(req, res);
      return;
    case "coins/checkin":
      await coinsCheckin(req, res);
      return;
    case "payouts/request":
      await payoutsRequest(req, res);
      return;
    case "qr/redeem":
      await qrRedeem(req, res);
      return;
    default:
      jsonError(res, 404, `Unknown API route: ${route}`);
  }
}
