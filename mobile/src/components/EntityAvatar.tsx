import React from 'react';
import type { StyleProp, ViewStyle } from 'react-native';
import { Avatar } from 'react-native-paper';
import { authImageSource } from '@/api/files';
import { projectAvatarColor, userAvatarColor } from '@/theme/avatarPools';

interface BaseProps {
  size: number;
  name?: string | null;
  style?: StyleProp<ViewStyle>;
}

interface UserAvatarProps extends BaseProps {
  avatarUrl?: string | null;
  avatarKey?: string | null;
}

interface ProjectAvatarProps extends BaseProps {
  avatarKey?: string | null;
  avatarUrl?: string | null;
}

/** Avatar người dùng: ảnh upload nếu có, ngược lại icon người trong pool màu. */
export function UserAvatar({ size, name, avatarUrl, avatarKey, style }: UserAvatarProps) {
  const source = authImageSource(avatarUrl);
  if (source) return <Avatar.Image size={size} source={source} style={style} />;
  return (
    <Avatar.Icon
      size={size}
      icon="account"
      color="#FFFFFF"
      style={[{ backgroundColor: userAvatarColor(avatarKey, name) }, style]}
    />
  );
}

/** Avatar dự án: ảnh upload nếu có, ngược lại icon cặp hồ sơ trong pool màu. */
export function ProjectAvatar({ size, name, avatarKey, avatarUrl, style }: ProjectAvatarProps) {
  const source = authImageSource(avatarUrl);
  if (source) return <Avatar.Image size={size} source={source} style={style} />;
  return (
    <Avatar.Icon
      size={size}
      icon="briefcase"
      color="#FFFFFF"
      style={[{ backgroundColor: projectAvatarColor(avatarKey, name) }, style]}
    />
  );
}
