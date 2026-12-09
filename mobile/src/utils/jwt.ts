/** Đọc exp phục vụ thời điểm refresh phía client; backend luôn tự xác thực chữ ký. */
export function tokenExpiresSoon(token: string, now = Date.now()): boolean {
  try {
    const alphabet = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/';
    const input = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/');
    let bits = 0; let value = 0; let payload = '';
    for (const character of input) {
      if (character === '=') break;
      const digit = alphabet.indexOf(character);
      if (digit < 0) return true;
      value = (value << 6) | digit; bits += 6;
      if (bits >= 8) { bits -= 8; payload += String.fromCharCode((value >> bits) & 255); }
    }
    const expiry: unknown = JSON.parse(payload).exp;
    return typeof expiry !== 'number' || expiry * 1000 <= now + 30000;
  } catch { return true; }
}
