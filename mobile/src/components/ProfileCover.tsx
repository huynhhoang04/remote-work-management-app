import React from 'react';
import { StyleSheet, View, type StyleProp, type ViewStyle } from 'react-native';
import { Icon } from 'react-native-paper';
import { profileCoverFor } from '@/theme/avatarPools';

interface Props {
  coverKey?: string | null;
  iconSize?: number;
  style?: StyleProp<ViewStyle>;
}

/** Ảnh nền hồ sơ cá nhân theo pool chủ đề. */
export function ProfileCover({ coverKey, iconSize = 64, style }: Props) {
  const cover = profileCoverFor(coverKey);
  return (
    <View pointerEvents="none" style={[styles.cover, { backgroundColor: cover.colors[0] }, style]}>
      <View style={[styles.glow, { backgroundColor: cover.colors[1] }]} />
      <View style={[styles.ring, { borderColor: cover.colors[1] }]} />
      <Icon source={cover.icon} size={iconSize} color="rgba(255,255,255,0.24)" />
    </View>
  );
}

const styles = StyleSheet.create({
  cover: { alignItems: 'flex-end', justifyContent: 'flex-end', overflow: 'hidden', padding: 10 },
  glow: { borderRadius: 110, height: 220, opacity: 0.55, position: 'absolute', right: -40, top: -90, width: 220 },
  ring: { borderRadius: 70, borderWidth: 14, bottom: -70, height: 140, opacity: 0.35, position: 'absolute', right: 30, width: 140 },
});
