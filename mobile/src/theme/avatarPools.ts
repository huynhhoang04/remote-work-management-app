/** Bảng màu avatar mặc định cho user/project và pool ảnh nền dự án. */

export const USER_AVATAR_COLORS = [
  '#2E9E83', '#5B7CE8', '#C05C9E', '#D9822B', '#7A5AF8', '#3D9BB8', '#8E6BBE', '#C95656',
];

export const PROJECT_AVATAR_COLORS = [
  '#4F6BED', '#2E9E83', '#B45FD1', '#D9822B', '#3D9BB8', '#7A5AF8', '#C95656', '#5B8E4E',
];

/** Màu icon/chữ cho 3 loại tag trong chat. */
export const MENTION_COLORS = {
  everyone: '#2E9E83',
  user: '#5B7CE8',
  task: '#D9822B',
  ai: '#B45FD1',
} as const;

export interface ProjectCoverTheme {
  key: string;
  label: string;
  icon: string;
  colors: [string, string];
}

export const PROJECT_COVERS: ProjectCoverTheme[] = [
  { key: 'cover-1', label: 'Máy tính', icon: 'laptop', colors: ['#1E3A5F', '#3B6EA5'] },
  { key: 'cover-2', label: 'Lịch làm việc', icon: 'calendar-month-outline', colors: ['#3A2C5E', '#7A5AF8'] },
  { key: 'cover-3', label: 'Tiến độ', icon: 'chart-line', colors: ['#173F35', '#2E9E83'] },
  { key: 'cover-4', label: 'Hồ sơ', icon: 'briefcase-outline', colors: ['#4A2B2B', '#C95656'] },
  { key: 'cover-5', label: 'Thời hạn', icon: 'clock-outline', colors: ['#4A351B', '#D9822B'] },
  { key: 'cover-6', label: 'Đội nhóm', icon: 'account-group-outline', colors: ['#1F3A4A', '#3D9BB8'] },
];

export const PROFILE_COVERS: ProjectCoverTheme[] = [
  { key: 'profile-1', label: 'Sáng tạo', icon: 'palette-outline', colors: ['#3A2C5E', '#7A5AF8'] },
  { key: 'profile-2', label: 'Tập trung', icon: 'target', colors: ['#173F35', '#2E9E83'] },
  { key: 'profile-3', label: 'Năng lượng', icon: 'lightning-bolt-outline', colors: ['#4A351B', '#D9822B'] },
  { key: 'profile-4', label: 'Cân bằng', icon: 'leaf', colors: ['#1F3A4A', '#3D9BB8'] },
];

function hash(value: string): number {
  let result = 0;
  for (let index = 0; index < value.length; index += 1) {
    result = (result * 31 + value.charCodeAt(index)) % 100000;
  }
  return result;
}

function keyIndex(key: string | null | undefined, prefix: string, count: number): number | null {
  if (!key || !key.startsWith(`${prefix}-`)) return null;
  const parsed = Number.parseInt(key.slice(prefix.length + 1), 10);
  return Number.isFinite(parsed) && parsed >= 1 && parsed <= count ? parsed - 1 : null;
}

/** Màu avatar người dùng; ưu tiên key lưu ở backend, fallback theo tên. */
export function userAvatarColor(key?: string | null, seed?: string | null): string {
  const index = keyIndex(key, 'user', USER_AVATAR_COLORS.length);
  return USER_AVATAR_COLORS[index ?? hash(seed ?? '') % USER_AVATAR_COLORS.length];
}

/** Màu avatar dự án; ưu tiên key lưu ở backend, fallback theo tên. */
export function projectAvatarColor(key?: string | null, seed?: string | null): string {
  const index = keyIndex(key, 'project', PROJECT_AVATAR_COLORS.length);
  return PROJECT_AVATAR_COLORS[index ?? hash(seed ?? '') % PROJECT_AVATAR_COLORS.length];
}

/** Ảnh nền dự án theo key; fallback cover-1. */
export function projectCoverFor(key?: string | null): ProjectCoverTheme {
  return PROJECT_COVERS.find((cover) => cover.key === key) ?? PROJECT_COVERS[0];
}

/** Ảnh nền hồ sơ theo key; fallback profile-1. */
export function profileCoverFor(key?: string | null): ProjectCoverTheme {
  return PROFILE_COVERS.find((cover) => cover.key === key) ?? PROFILE_COVERS[0];
}
