import { Tabs } from 'expo-router';
import React from 'react';

/** Các route tab dùng footer toàn cục của AppShell. */
export default function TabsLayout() {
  return (
    <Tabs screenOptions={{ headerShown: false }} tabBar={() => null}>
      <Tabs.Screen name="today" />
      <Tabs.Screen name="deadlines" />
      <Tabs.Screen name="notifications" />
      <Tabs.Screen name="profile" />
      <Tabs.Screen name="projects" />
      <Tabs.Screen name="chat" />
    </Tabs>
  );
}
