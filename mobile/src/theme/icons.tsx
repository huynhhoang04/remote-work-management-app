import React from 'react';
import { Text } from 'react-native';
import Ionicons from '@expo/vector-icons/Ionicons';

type IconName = keyof typeof Ionicons.glyphMap;

/** Một họ icon nét bo tròn cho cả Paper và màn hình, giữ alias semantic của app. */
const aliases: Record<string, IconName> = {
  account: 'person-outline', 'account-outline': 'person-outline', 'account-circle-outline': 'person-circle-outline',
  'account-check-outline': 'person-add-outline', 'account-edit-outline': 'create-outline',
  'account-group-outline': 'people-outline', 'account-multiple-plus-outline': 'people-outline', 'account-plus-outline': 'person-add-outline',
  'alert-circle-outline': 'alert-circle-outline', 'alert-outline': 'warning-outline',
  android: 'logo-android', at: 'at-outline', 'bell-outline': 'notifications-outline', 'bell-off-outline': 'notifications-off-outline',
  'calendar-blank-outline': 'calendar-outline', 'calendar-check-outline': 'calendar-outline',
  'calendar-clock-outline': 'calendar-outline', 'calendar-edit': 'calendar-outline', 'calendar-month-outline': 'calendar-outline',
  'calendar-outline': 'calendar-outline', 'calendar-start': 'calendar-outline', 'calendar-today': 'today-outline',
  camera: 'camera-outline', 'camera-outline': 'camera-outline', cancel: 'close-circle-outline',
  'chart-bar': 'stats-chart-outline', 'chart-box-outline': 'analytics-outline', 'chart-line': 'trending-up-outline',
  laptop: 'laptop-outline', palette: 'color-palette-outline', 'palette-outline': 'color-palette-outline',
  target: 'locate-outline', 'lightning-bolt-outline': 'flash-outline', leaf: 'leaf-outline',
  sparkles: 'sparkles-outline', 'sparkles-outline': 'sparkles-outline',
  chat: 'chatbubble-outline',
  check: 'checkmark-outline', 'check-all': 'checkmark-done-outline', 'check-circle': 'checkmark-circle', 'check-circle-outline': 'checkmark-circle-outline',
  'checkbox-marked-outline': 'checkbox-outline', 'checkbox-marked': 'checkbox', 'checkbox-blank-outline': 'square-outline',
  'checkbox-intermediate': 'remove-circle-outline', 'checkbox-indeterminate': 'remove-circle-outline',
  'radiobox-marked': 'radio-button-on-outline', 'radiobox-blank': 'radio-button-off-outline',
  'chevron-double-down': 'chevron-down-circle-outline', 'chevron-down': 'chevron-down-outline', 'chevron-up': 'chevron-up-outline',
  'chevron-left': 'chevron-back-outline', 'chevron-right': 'chevron-forward-outline',
  'arrow-left': 'arrow-back-outline', 'arrow-right': 'arrow-forward-outline', 'arrow-down': 'arrow-down-outline', 'arrow-up': 'arrow-up-outline',
  circle: 'ellipse', 'circle-outline': 'ellipse-outline', 'clipboard-text-outline': 'clipboard-outline',
  'clock-alert-outline': 'time-outline', 'clock-outline': 'time-outline', close: 'close-outline', 'cog-outline': 'settings-outline',
  'comment-outline': 'chatbubble-outline', 'content-copy': 'copy-outline', 'content-save-outline': 'save-outline',
  'dots-horizontal': 'ellipsis-horizontal-outline', 'dots-vertical': 'ellipsis-vertical-outline',
  download: 'download-outline', 'download-outline': 'download-outline', email: 'mail-outline',
  'email-open-outline': 'mail-open-outline', 'email-outline': 'mail-outline', 'emoticon-outline': 'happy-outline',
  'eye-off-outline': 'eye-off-outline', 'eye-outline': 'eye-outline', file: 'document-outline',
  'file-excel-outline': 'document-text-outline', 'file-image-outline': 'image-outline', 'file-outline': 'document-outline',
  'file-pdf-box': 'document-text-outline', 'file-word-outline': 'document-text-outline',
  'filter-off-outline': 'filter-outline', 'filter-outline': 'filter-outline',
  'folder-outline': 'folder-outline', 'folder-plus-outline': 'folder-open-outline', 'format-title': 'text-outline',
  heart: 'heart-outline', history: 'time-outline', 'home-variant-outline': 'home-outline',
  image: 'image-outline', 'image-outline': 'image-outline', 'label-outline': 'pricetag-outline',
  'link-off': 'unlink-outline', 'link-plus': 'link-outline', 'link-variant': 'link-outline',
  loading: 'sync-outline', 'lock-check-outline': 'shield-checkmark-outline', 'lock-outline': 'lock-closed-outline', 'lock-reset': 'key-outline',
  logout: 'log-out-outline', menu: 'menu-outline', 'menu-down': 'chevron-down-outline',
  'message-outline': 'chatbubble-outline', 'message-plus-outline': 'chatbubble-ellipses-outline', 'message-text-outline': 'chatbubbles-outline',
  'message-reply-text-outline': 'chatbubble-ellipses-outline', 'magnify': 'search-outline', numeric: 'keypad-outline',
  paperclip: 'attach-outline', 'pencil-outline': 'create-outline', plus: 'add-outline', minus: 'remove-outline',
  pound: 'pricetag-outline', refresh: 'refresh-outline', reply: 'return-up-back-outline', send: 'send-outline',
  'trash-can-outline': 'trash-outline', tray: 'file-tray-outline', 'view-column-outline': 'albums-outline', 'view-list-outline': 'list-outline',
  'weather-night': 'moon-outline', 'weather-sunny': 'sunny-outline', 'white-balance-sunny': 'sunny-outline', web: 'globe-outline',
  'tune-variant': 'options-outline', 'information-outline': 'information-circle-outline', 'close-circle': 'close-circle-outline',
};

interface Props { name: string; size: number; color?: string; direction?: 'ltr' | 'rtl' }

/** Paper gọi renderer này cho cả icon mặc định trong input, menu và checkbox. */
export function AppIcon({ name, size, color, direction = 'ltr' }: Props) {
  if (name === 'pound') return <Text accessible={false} accessibilityElementsHidden importantForAccessibility="no-hide-descendants" style={{ fontSize: size, color, fontWeight: '400' }}>#</Text>;
  const resolved = aliases[name] ?? (name in Ionicons.glyphMap ? name as IconName : 'help-circle-outline');
  return <Ionicons name={resolved} size={size} color={color} accessible={false} accessibilityElementsHidden importantForAccessibility="no-hide-descendants" style={direction === 'rtl' ? { transform: [{ scaleX: -1 }] } : undefined} />;
}

// Paper gọi icon như callback; tạo React element để compiler không gọi hook trong callback.
function renderIcon(props: Props) {
  'use no memo';
  return <AppIcon {...props} />;
}
export const paperIconSettings = { icon: renderIcon };
