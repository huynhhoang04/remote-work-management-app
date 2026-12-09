import type { ConversationDto, MessageDto, SendMessagePayload, ReactionDto, DirectCandidateDto, PageDto, FileDto } from '../types/api';
import { uploadMultipart, type UploadableFile } from './files';
import { api } from './client';

/** API chat REST — docs/plan-backend/02-danh-sach-api.md §8. */
export const chatApi = {
  candidates(q?: string): Promise<DirectCandidateDto[]> {
    return api.get<DirectCandidateDto[]>('/conversations/direct-candidates', { params: { q } }).then((response) => response.data);
  },
  preference(id: string, muted: boolean): Promise<ConversationDto> {
    return api.patch<ConversationDto>(`/conversations/${id}/preferences`, { muted }).then((response) => response.data);
  },
  upload(id: string, file: UploadableFile): Promise<FileDto> { return uploadMultipart(`/conversations/${id}/uploads`, file); },
  removeUpload(id: string, fileId: string): Promise<void> { return api.delete(`/conversations/${id}/uploads/${fileId}`).then(() => undefined); },
  react(messageId: string, key: string, added: boolean): Promise<ReactionDto[]> {
    const path = `/messages/${messageId}/reactions/${key}`;
    return (added ? api.put<ReactionDto[]>(path) : api.delete<ReactionDto[]>(path)).then((response) => response.data);
  },
  media(id: string, kind: 'IMAGE' | 'FILE', page = 0): Promise<PageDto<FileDto>> {
    return api.get<PageDto<FileDto>>(`/conversations/${id}/media`, { params: { kind, page, size: 20 } }).then((response) => response.data);
  },
  links(id: string, page = 0): Promise<PageDto<MessageDto>> {
    return api.get<PageDto<MessageDto>>(`/conversations/${id}/media`, { params: { kind: 'LINK', page, size: 20 } }).then((response) => response.data);
  },
  channels(projectId: string): Promise<ConversationDto[]> {
    return api.get<ConversationDto[]>(`/projects/${projectId}/chat-channels`).then((response) => response.data);
  },
  conversation(id: string): Promise<ConversationDto> {
    return api.get<ConversationDto>(`/conversations/${id}`).then((response) => response.data);
  },
  createChannel(projectId: string, name: string): Promise<ConversationDto> {
    return api.post<ConversationDto>(`/projects/${projectId}/chat-channels`, { name }).then((response) => response.data);
  },
  updateChannel(id: string, name: string, version: number): Promise<ConversationDto> {
    return api.patch<ConversationDto>(`/conversations/${id}`, { name, version }).then((response) => response.data);
  },
  deleteChannel(id: string, version: number): Promise<void> {
    return api.delete(`/conversations/${id}`, { params: { version } }).then(() => undefined);
  },
  conversations(): Promise<ConversationDto[]> {
    return api.get<ConversationDto[]>('/conversations').then((response) => response.data);
  },

  createDirect(userId: string): Promise<ConversationDto> {
    return api
      .post<ConversationDto>('/conversations', { userId })
      .then((response) => response.data);
  },

  messages(conversationId: string, before?: string, size = 30, beforeId?: string): Promise<MessageDto[]> {
    return api
      .get<MessageDto[]>(`/conversations/${conversationId}/messages`, {
        params: { before: before ?? undefined, beforeId, size },
      })
      .then((response) => response.data);
  },

  send(
    conversationId: string,
    payload: SendMessagePayload,
  ): Promise<MessageDto> {
    return api
      .post<MessageDto>(`/conversations/${conversationId}/messages`, payload)
      .then((response) => response.data);
  },

  markRead(conversationId: string, lastReadMessageId: string): Promise<void> {
    return api
      .patch<void>(`/conversations/${conversationId}/read`, { lastReadMessageId })
      .then(() => undefined);
  },
};
