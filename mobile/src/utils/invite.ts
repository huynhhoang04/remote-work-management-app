/** Chỉ lưu mã mời 12 ký tự, không nhận URL điều hướng tùy ý từ deep link. */
export function normalizeInviteCode(value: unknown): string | null {
  if (typeof value !== 'string') return null;
  const code = value.trim().toUpperCase();
  return /^[A-Z0-9]{12}$/.test(code) ? code : null;
}
