import { tokenExpiresSoon } from '../jwt';
function token(exp: number) { return `header.${btoa(JSON.stringify({ exp })).replace(/=/g, '')}.signature`; }
test('refresh trước khi token hết hạn để reconnect socket không lặp 401', () => {
  expect(tokenExpiresSoon(token(200), 100000)).toBe(false);
  expect(tokenExpiresSoon(token(120), 100000)).toBe(true);
  expect(tokenExpiresSoon('invalid', 100000)).toBe(true);
});
