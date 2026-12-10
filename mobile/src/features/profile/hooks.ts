import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { filesApi, type UploadableFile } from '../../api/files';
import { usersApi } from '../../api/users';
import type { UpdateProfilePayload } from '../../types/api';
import { useSession } from '../../store/session';

export function useMe() {
  return useQuery({ queryKey: ['me'], queryFn: usersApi.me });
}

export function useUpdateMe() {
  const { updateUser } = useSession();
  const queryClient = useQueryClient();

  return useMutation({
    mutationFn: (payload: UpdateProfilePayload) => usersApi.updateMe(payload),
    onSuccess: async (user) => {
      await updateUser(user);
      queryClient.setQueryData(['me'], user);
      await queryClient.invalidateQueries({ queryKey: ['user-profile'] });
    },
  });
}

export function useUploadAvatar() {
  const { updateUser } = useSession();
  const queryClient = useQueryClient();

  return useMutation({
    mutationFn: (file: UploadableFile) => filesApi.uploadAvatar(file),
    onSuccess: async (user) => {
      await updateUser(user);
      queryClient.setQueryData(['me'], user);
      await queryClient.invalidateQueries({ queryKey: ['user-profile'] });
    },
  });
}

export function usePublicProfile(id: string) {
  return useQuery({ queryKey: ['user-profile', id], queryFn: () => usersApi.profile(id), enabled: Boolean(id) });
}
export function useNotificationPreferences(enabled = true) {
  return useQuery({ queryKey: ['notification-preferences'], queryFn: usersApi.notificationPreferences, enabled });
}
export function useSetNotificationPreferences() {
  const client = useQueryClient();
  return useMutation({ mutationFn: usersApi.setNotificationPreferences,
    onSuccess: (value) => { client.setQueryData(['notification-preferences'], value); },
  });
}
