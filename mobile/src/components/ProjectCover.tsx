import React from 'react';
import { StyleSheet, View, type StyleProp, type ViewStyle } from 'react-native';
import { Icon } from 'react-native-paper';
import { projectCoverFor } from '@/theme/avatarPools';

interface Props {
  coverKey?: string | null;
  iconSize?: number;
  style?: StyleProp<ViewStyle>;
}

/** Ảnh nền chủ đề công việc cho header dự án (không phụ thuộc ảnh mạng). */
export function ProjectCover({ coverKey, iconSize = 132, style }: Props) {
  const cover = projectCoverFor(coverKey);
  return (
    <View pointerEvents="none" style={[styles.cover, { backgroundColor: cover.colors[0] }, style]}>
      <View style={[styles.glow, { backgroundColor: cover.colors[1] }]} />
      <View style={[styles.ring, { borderColor: cover.colors[1] }]} />
      <Icon source={cover.icon} size={iconSize} color="rgba(255,255,255,0.22)" />
    </View>
  );
}

const styles = StyleSheet.create({
  cover: { alignItems: 'flex-end', justifyContent: 'flex-end', overflow: 'hidden', padding: 12 },
  glow: { borderRadius: 130, height: 260, opacity: 0.55, position: 'absolute', right: -50, top: -100, width: 260 },
  ring: { borderRadius: 90, borderWidth: 18, bottom: -90, height: 180, opacity: 0.35, position: 'absolute', right: 36, width: 180 },
});
