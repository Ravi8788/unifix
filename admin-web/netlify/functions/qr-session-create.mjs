import { invokeQrHandler } from "./qr-login-runtime.mjs";

export async function handler(event) {
  return invokeQrHandler("create", event);
}
