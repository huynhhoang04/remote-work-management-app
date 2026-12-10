import { useQueryClient } from '@tanstack/react-query';
import type * as NotificationsType from 'expo-notifications';
import { router } from 'expo-router';
import { useEffect } from 'react';
import { parseStompBody, realtime } from '../../api/ws';
import { useSession } from '../../store/session';
import type { NotificationDto } from '../../types/api';
import { registerForPushNotifications, unregisterPushNotifications } from '../push/push';
import { useNotificationPreferences } from '../profile/hooks';
import { Notifications } from '../push/safeNotifications';

interface PushData {
  refType?: string;
  refId?: string;
}

function openFromNotification(data: PushData | undefined): void {
  if (!data?.refId) return;
  if (data.refType === 'TASK') {
    router.push(`/tasks/${data.refId}`);
  } else if (data.refType === 'CONVERSATION') {
    router.push(`/chat/${data.refId}`);
  }
}

function dataOf(notification: NotificationsType.Notification): PushData | undefined {
  return notification.request.content.data as PushData | undefined;
}

/**
 * Cầu nối realtime toàn app: STOMP notification, badge chưa đọc, đăng ký push,
 * điều hướng khi bấm thông báo.
 * @reference docs/plan-app/02-phase-2.md §5.7, §5.10
 */
export function RealtimeBridge() {
  const { isAuthenticated } = useSession();
  const queryClient = useQueryClient();
  const preferences = useNotificationPreferences(isAuthenticated);
  useEffect(() => {
    if (isAuthenticated && preferences.data?.pushEnabled) void registerForPushNotifications();
  }, [isAuthenticated, preferences.data?.pushEnabled]);

  useEffect(() => {
    if (!isAuthenticated) return;

    realtime.start();

    const unsubscribe = realtime.subscribe('/user/queue/notifications', (message) => {
      const notification = parseStompBody<NotificationDto>(message);
      if (!notification) return;
      // Delivery retry có thể phát lại cùng notificationId; badge luôn đọc số đếm từ server.
      void queryClient.invalidateQueries({ queryKey: ['notifications', 'unread'] });
      if (notification.type === 'CHAT_EVENT_REMINDER' && notification.refId) {
        void queryClient.invalidateQueries({ queryKey: ['chat-reminders', notification.refId] });
        void queryClient.invalidateQueries({ queryKey: ['chat-reminder-history', notification.refId] });
      }
      void queryClient.invalidateQueries({ queryKey: ['notifications'], exact: true });
      void queryClient.invalidateQueries({ queryKey: ['conversations'] });
    });

    let responseSubscription: { remove: () => void } | undefined;

    if (Notifications) {
      try {
        responseSubscription = Notifications.addNotificationResponseReceivedListener((response) => {
          openFromNotification(dataOf(response.notification));
        });

        void Notifications.getLastNotificationResponseAsync().then((response) => {
          if (response) openFromNotification(dataOf(response.notification));
        });
      } catch {
        // Expo Go / native module không khả dụng
      }
    }

    return () => {
      unsubscribe();
      responseSubscription?.remove();
      void realtime.stop();
      void unregisterPushNotifications();
    };
  }, [isAuthenticated, queryClient]);

  return null;
}
