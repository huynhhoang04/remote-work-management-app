import React from 'react';
import { Image, StyleSheet, View, type StyleProp, type ViewStyle } from 'react-native';
import { Icon } from 'react-native-paper';
import { authImageSource } from '@/api/files';
import { projectCoverFor } from '@/theme/avatarPools';

interface Props {
  coverKey?: string | null;
  coverUrl?: string | null;
  iconSize?: number;
  style?: StyleProp<ViewStyle>;
}

/** Ảnh nền chủ đề công việc hoặc ảnh upload cho header dự án. */
export function ProjectCover({ coverKey, coverUrl, iconSize = 132, style }: Props) {
  const source = authImageSource(coverUrl);
  if (source) {
    return (
      <View pointerEvents="none" style={[styles.cover, style]}>
        <Image source={source} resizeMode="cover" style={styles.image} />
      </View>
    );
  }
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
  image: { bottom: 0, left: 0, position: 'absolute', right: 0, top: 0 },
  glow: { borderRadius: 130, height: 260, opacity: 0.55, position: 'absolute', right: -50, top: -100, width: 260 },
  ring: { borderRadius: 90, borderWidth: 18, bottom: -90, height: 180, opacity: 0.35, position: 'absolute', right: 36, width: 180 },
});
