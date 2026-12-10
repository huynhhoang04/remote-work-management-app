import { Redirect, useLocalSearchParams } from 'expo-router';
import { normalizeInviteCode } from '@/utils/invite';
/** Tương thích link remoteapp://join?code= của lời mời cũ. */
export default function LegacyJoinLink() {
  const { code } = useLocalSearchParams<{ code?: string }>();
  const valid = normalizeInviteCode(code);
  return <Redirect href={valid ? `/projects/join?code=${valid}` : '/projects/join'} />;
}
