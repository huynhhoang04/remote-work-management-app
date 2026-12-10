/**
 * Design tokens dùng chung toàn app — không hardcode màu/spacing ở màn hình.
 * Palette tối theo nền Discord, theme sáng dùng nền trắng và cùng màu nhấn.
 * @reference docs/plan-app/01-phase-1.md §4.1
 */
export type AppColorScheme = 'light' | 'dark';

export const colors = {
  light: {
    primary: '#5865F2', brandPrimary: '#5865F2', onBrandPrimary: '#FFFFFF', onPrimary: '#FFFFFF', primaryContainer: '#E8EAFD',
    onPrimaryContainer: '#303A9F', accent: '#4752C4', surface: '#FFFFFF',
    surfaceVariant: '#F2F3F5', onSurface: '#1E1F22', onSurfaceVariant: '#4E5058',
    outline: '#80848E', error: '#B42332', onError: '#FFFFFF', success: '#167348',
    navy: '#E3E5E8', rail: '#E3E5E8', navigationSurface: '#F2F3F5',
    surfaceRaised: '#F2F3F5', surfaceSelected: '#E8EAFD', divider: '#E3E5E8',
    link: '#4752C4', warning: '#845900',
  },
  dark: {
    primary: '#5865F2', brandPrimary: '#5865F2', onBrandPrimary: '#FFFFFF', onPrimary: '#FFFFFF', primaryContainer: '#353B68',
    onPrimaryContainer: '#DEE1FF', accent: '#9BA5FF', surface: '#313338',
    surfaceVariant: '#383A40', onSurface: '#F2F3F5', onSurfaceVariant: '#B5BAC1',
    outline: '#6D6F78', error: '#FF8A8A', onError: '#481318', success: '#69D6A0',
    navy: '#1E1F22', rail: '#1E1F22', navigationSurface: '#2B2D31',
    surfaceRaised: '#383A40', surfaceSelected: '#404249', divider: '#3F4147',
    link: '#9BA5FF', warning: '#F3C969',
  },
} as const;

/** Màu chip vai trò trong dự án. */
export const roleColors: Record<string, string> = {
  OWNER: '#F97316',
  ADMIN: '#7C3AED',
  MEMBER: '#2C63E8',
  VIEWER: '#64748B',
};

/** Màu trạng thái công việc (Kanban + chip). */
export const statusColors: Record<string, string> = {
  TODO: '#818CF8',
  DOING: '#F3B455',
  REVIEW: '#B197FC',
  DONE: '#16A34A',
};

/** Màu độ ưu tiên. */
export const priorityColors: Record<string, string> = {
  LOW: '#64748B',
  MEDIUM: '#0EA5E9',
  HIGH: '#F97316',
  URGENT: '#DC2626',
};

/** Màu avatar chữ cái (chọn theo hash tên — ổn định giữa các lần render). */
export const avatarColors = ['#2C63E8', '#7C3AED', '#0EA5E9', '#F97316', '#16A34A', '#DB2777'];

export const spacing = { xs: 4, sm: 8, md: 12, lg: 16, xl: 24, xxl: 32 } as const;

export const radius = { xs: 4, sm: 8, md: 12, lg: 16, xl: 20, pill: 999 } as const;

export const typography = {
  title: { fontSize: 20, fontWeight: '700' as const, letterSpacing: 0.1 },
  subtitle: { fontSize: 16, fontWeight: '600' as const, letterSpacing: 0.1 },
  body: { fontSize: 14, fontWeight: '400' as const, letterSpacing: 0.2 },
  caption: { fontSize: 12, fontWeight: '400' as const, letterSpacing: 0.3 },
  label: { fontSize: 11, fontWeight: '600' as const, letterSpacing: 0.4 },
};

/** Kích thước điều hướng, lịch và vùng chạm dùng chung. */
export const layout = {
  touchTarget: 48, railWidth: 72, footerHeight: 64, drawerMaxWidth: 480,
  wideBreakpoint: 960, dockedDrawerWidth: 312,
  drawerEdge: 24, avatarSize: 44, calendarRadius: 24, contentMaxWidth: 720,
} as const;

/** Chuyển động điều hướng, Reanimated tự tôn trọng Reduce Motion hệ thống. */
export const motion = { drawerOpen: 220, drawerClose: 180 } as const;

/** Màu chữ semantic đã tách khỏi màu chấm để giữ tương phản cả hai theme. */
export const statusInk = {
  light: { TODO: '#4752C4', DOING: '#845900', REVIEW: '#6941C6', DONE: '#167348' },
  dark: { TODO: '#A8AEFF', DOING: '#F3C969', REVIEW: '#C9B4FF', DONE: '#69D6A0' },
} as const;
export const priorityInk = {
  light: { LOW: '#475467', MEDIUM: '#175CD3', HIGH: '#9A3412', URGENT: '#B42332' },
  dark: { LOW: '#B5BAC1', MEDIUM: '#8DBAFF', HIGH: '#FFB786', URGENT: '#FF9AA2' },
} as const;
