/**
 * Kiểu dữ liệu khớp DTO backend (docs/plan-backend/02-danh-sach-api.md).
 */
export type ProjectRole = 'OWNER' | 'ADMIN' | 'MEMBER' | 'VIEWER';

export interface UserDto {
  id: string;
  email: string;
  fullName: string;
  avatarUrl?: string | null;
  avatarKey?: string | null;
  coverKey?: string | null;
  aboutMe?: string | null;
  customStatus?: string | null;
  statusExpiresAt?: string | null;
  createdAt?: string;
}

export interface TokenResponse {
  accessToken: string;
  refreshToken: string;
  accessTokenExpiresAt: string;
  user: UserDto;
}

export interface ProjectDto {
  id: string;
  name: string;
  description?: string | null;
  ownerId: string;
  role: ProjectRole;
  avatarKey?: string | null;
  coverKey?: string | null;
  avatarUrl?: string | null;
  coverUrl?: string | null;
  aiPrompt?: string | null;
  createdAt: string;
}

export interface BoardDto {
  id: string;
  projectId: string;
  projectName?: string | null;
  name: string;
  defaultBoard: boolean;
  position: number;
  version: number;
}

export interface MemberDto {
  userId: string;
  fullName: string;
  email: string;
  avatarKey?: string | null;
  role: ProjectRole;
  joinedAt: string;
}

export interface InviteDto {
  id: string;
  code: string;
  inviteUrl: string;
  targetEmail?: string | null;
  emailDeliveryState?: 'PENDING' | 'SENDING' | 'SENT' | 'FAILED' | 'CANCELLED' | null;
  sentAt?: string | null;
  nextResendAt?: string | null;
  lastError?: string | null;
  expiresAt?: string | null;
}

export interface ApiErrorBody {
  timestamp?: string;
  status?: number;
  code?: string;
  message?: string;
  path?: string;
}

export interface PageDto<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}

// ---------------------------------------------------------------------------
// Task
// ---------------------------------------------------------------------------

export type TaskStatus = 'TODO' | 'DOING' | 'REVIEW' | 'DONE';
export type TaskPriority = 'LOW' | 'MEDIUM' | 'HIGH' | 'URGENT';

export interface LabelDto {
  id: string;
  name: string;
  color: string;
}

export interface TaskAssigneeDto {
  userId: string;
  fullName: string;
  avatarKey?: string | null;
}

export interface SubtaskDto {
  id: string;
  title: string;
  done: boolean;
  position: number;
}

export interface FileDto {
  id: string;
  name: string;
  mimeType: string;
  size: number;
  url: string;
  taskId?: string | null;
  messageId?: string | null;
}

export interface TaskDto {
  boardId?: string;
  id: string;
  projectId: string;
  parentTaskId?: string | null;
  title: string;
  description?: string | null;
  status: TaskStatus;
  priority: TaskPriority;
  startDate?: string | null;
  deadline?: string | null;
  position: number;
  createdBy: string;
  completedAt?: string | null;
  version: number;
  assignees: TaskAssigneeDto[];
  labels: LabelDto[];
  subtasks: SubtaskDto[];
  attachments: FileDto[];
  commentCount: number;
  createdAt: string;
  updatedAt: string;
}

export interface CommentDto {
  id: string;
  taskId: string;
  userId: string;
  fullName: string;
  avatarKey?: string | null;
  content: string;
  createdAt: string;
  updatedAt: string;
}

export interface CreateTaskPayload {
  boardId?: string;
  assignmentReason?: string;
  clientRequestId?: string;
  projectId: string;
  title: string;
  description?: string;
  status?: TaskStatus;
  priority?: TaskPriority;
  startDate?: string | null;
  deadline?: string | null;
  labelIds?: string[];
  assigneeIds?: string[];
  parentTaskId?: string | null;
  position?: number | null;
  version?: number;
}

export type UpdateTaskPayload = Omit<CreateTaskPayload, 'projectId'>;

// ---------------------------------------------------------------------------
// Schedule & stats
// ---------------------------------------------------------------------------

export interface ScheduleEventDto {
  blocksAssignment?: boolean;
  version?: number;
  id: string;
  title: string;
  description?: string | null;
  startTime: string;
  endTime: string;
  taskId?: string | null;
  createdAt: string;
}

export interface PersonalCalendarItemDto {
  id: string;
  type: 'PERSONAL_EVENT' | 'TASK';
  title: string;
  description?: string | null;
  startTime: string;
  endTime: string;
  taskId?: string | null;
  projectId?: string | null;
  projectName?: string | null;
  boardId?: string | null;
  boardName?: string | null;
  blocksAssignment: boolean;
}

export interface ScheduleEventPayload {
  blocksAssignment?: boolean;
  version?: number;
  title: string;
  description?: string | null;
  startTime: string;
  endTime: string;
  taskId?: string | null;
}

export interface AvailabilityDto {
  checkedAt: string;
  members: { userId: string; busyIntervals: { startTime: string; endTime: string }[] }[];
}

export interface TaskBriefDto {
  id: string;
  projectId: string;
  title: string;
  status: TaskStatus;
  priority: TaskPriority;
  deadline?: string | null;
}

export interface DeadlineDto extends TaskBriefDto {
  projectName: string;
  boardId: string;
  boardName: string;
}

export interface EventBriefDto {
  id: string;
  title: string;
  startTime: string;
  endTime: string;
  taskId?: string | null;
}

export interface TodayDto {
  overdueTasks: TaskBriefDto[];
  dueTodayTasks: TaskBriefDto[];
  upcomingTasks: TaskBriefDto[];
  todayEvents: EventBriefDto[];
}

export interface CountPointDto {
  period: string;
  count: number;
}

export interface MyStatsDto {
  completedPerDay: CountPointDto[];
  completedPerWeek: CountPointDto[];
  completedPerMonth: CountPointDto[];
  onTimeRate: number;
}

export interface MemberStatDto {
  userId: string;
  fullName: string;
  avatarKey?: string | null;
  total: number;
  done: number;
}

export interface ProjectStatsDto {
  totalTasks: number;
  perStatus: Record<string, number>;
  percentDone: number;
  overdueCount: number;
  perMember: MemberStatDto[];
}

// ---------------------------------------------------------------------------
// Notification
// ---------------------------------------------------------------------------

export type NotificationType =
  | 'TASK_ASSIGNED'
  | 'MENTION'
  | 'REMIND_1D'
  | 'REMIND_1H'
  | 'OVERDUE'
  | 'MESSAGE';

export interface NotificationDto {
  id: string;
  type: NotificationType | string;
  title: string;
  body: string;
  refType?: string | null;
  refId?: string | null;
  readAt?: string | null;
  createdAt: string;
}

export interface UnreadCountDto {
  count: number;
}

// ---------------------------------------------------------------------------
// Chat
// ---------------------------------------------------------------------------

export type ConversationType = 'GROUP' | 'DIRECT';

export interface ChatMentionDto {
  everyone: boolean;
  users: { id: string; name: string }[];
  tasks: { id: string; title: string; status: string }[];
  ai?: boolean;
}

export interface AiChatTableDto {
  title?: string | null;
  columns: string[];
  rows: string[][];
}

export interface AiChatLinkDto {
  title: string;
  url?: string | null;
  fileId?: string | null;
  mimeType?: string | null;
}

export interface AiChatDto {
  status: 'READY' | 'FAILED';
  answer: string;
  table?: AiChatTableDto | null;
  links?: AiChatLinkDto[] | null;
  model?: string | null;
  error?: string | null;
}

export interface MessageDto {
  kind?: 'USER' | 'BOT_EVENT' | 'AI';
  botEvent?: BotEventDto | null;
  ai?: AiChatDto | null;
  mentions?: ChatMentionDto | null;
  senderAvatarUrl?: string | null;
  senderAvatarKey?: string | null;
  attachments?: FileDto[];
  reactions?: ReactionDto[];
  id: string;
  conversationId: string;
  senderId: string | null;
  senderName: string;
  content: string;
  replyToId?: string | null;
  clientMessageId?: string | null;
  createdAt: string;
}

export interface ConversationDto {
  peerId?: string | null;
  peerAvatarKey?: string | null;
  canSend?: boolean;
  sendBlockedReason?: string | null;
  muted?: boolean;
  version?: number;
  defaultChannel?: boolean;
  id: string;
  type: ConversationType;
  projectId?: string | null;
  name: string;
  lastReadMessageId?: string | null;
  unreadCount: number;
  lastMessage?: MessageDto | null;
  createdAt: string;
}

export interface ReadReceiptDto {
  conversationId: string;
  userId: string;
  lastReadMessageId: string;
  readAt: string;
}

export interface SendMessagePayload {
  attachmentIds?: string[];
  content: string;
  replyToId?: string | null;
  clientMessageId?: string | null;
  mentionUserIds?: string[];
  mentionTaskIds?: string[];
  mentionEveryone?: boolean;
  mentionAi?: boolean;
}

export interface ReactionDto { emojiKey: string; emoji: string; count: number; userIds: string[] }
export interface DirectCandidateDto { userId: string; fullName: string; avatarUrl?: string | null; avatarKey?: string | null; projectNames: string[] }

// ---------------------------------------------------------------------------
// Audit
// ---------------------------------------------------------------------------

export interface AuditLogDto {
  id: string;
  actorId: string | null;
  actorName?: string | null;
  action: string;
  entityType: string;
  entityId: string;
  metadata?: string | null;
  createdAt: string;
}

export interface BotEventDto {
  eventTitle: string; eventBody: string; eventUrl?: string | null;
  eventAt: string; timezone: string; ruleId: string; occurrenceId: string;
}
export interface ReminderSpecDto {
  title: string; body: string; eventUrl?: string | null; timezone: string;
  recurrenceType: 'ONCE' | 'WEEKLY'; startDate: string; eventTime: string;
  weekdays: number[]; weekCount: number; leadMinutes: number;
}
export interface ReminderDto {
  id: string; conversationId: string; spec: ReminderSpecDto; state: 'ACTIVE' | 'PAUSED' | 'CANCELLED' | 'COMPLETED';
  revision: number; version: number; pendingCount: number; sentCount: number; skippedCount: number; cancelledCount: number;
  nextSendAt?: string | null; createdAt: string;
}
export type ReminderPayload = ReminderSpecDto & { clientRequestId?: string; version?: number; state?: 'ACTIVE' | 'PAUSED' };
export interface ReminderPreviewDto {
  spec: ReminderSpecDto; total: number;
  occurrences: { eventAt: string; sendAt: string; offset: string; ambiguousTime: boolean }[];
}
export interface ReminderOccurrenceDto {
  id: string; revision: number; eventAt: string; sendAt: string; timezone: string; offset: string; ambiguousTime: boolean; state: 'PENDING' | 'SENT' | 'SKIPPED' | 'CANCELLED';
  messageId?: string | null; sentAt?: string | null; reason?: string | null;
  deliveries: { userId: string; state: string; wsState: string; pushState: string; attempts: number; lastError?: string | null }[];
}

export interface NotificationPreferenceDto { pushEnabled: boolean }
export type PublicProfileDto = Omit<UserDto, 'email'>;
export interface UpdateProfilePayload { fullName?: string; avatarUrl?: string | null; coverKey?: string; aboutMe?: string | null; customStatus?: string | null; statusExpiresAt?: string | null }
