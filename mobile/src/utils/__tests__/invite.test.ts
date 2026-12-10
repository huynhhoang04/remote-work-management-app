import { normalizeInviteCode } from '../invite';
test('accepts a normalized invitation code', () => {
  expect(normalizeInviteCode(' abcd1234efgh ')).toBe('ABCD1234EFGH');
});
test('rejects route injection and malformed deep-link values', () => {
  for (const value of [undefined, [], 'abc', '../login?x=1', 'ABCD1234EFGH/evil', 'https://evil']) expect(normalizeInviteCode(value)).toBeNull();
});
