import { invokeQrHandler } from "../lib/qr-login-runtime.mjs";

export async function handler(event) {
  return invokeQrHandler("create", event);
}
