import { fireEvent, render } from '@testing-library/react-native';
import React from 'react';
import { PaperProvider } from 'react-native-paper';
import type { MessageDto } from '../../types/api';
import { MessageBubble } from '../MessageBubble';

const message: MessageDto = {
  id: 'm2',
  conversationId: 'c1',
  senderId: 'u1',
  senderName: 'An',
  content: 'Mai họp lúc 9h nhé',
  replyToId: 'm1',
  clientMessageId: null,
  createdAt: new Date().toISOString(),
};

const replied: MessageDto = {
  ...message,
  id: 'm1',
  content: 'Chốt lịch họp',
  replyToId: null,
};

function renderWithTheme(ui: React.ReactElement) {
  return render(<PaperProvider>{ui}</PaperProvider>);
}

describe('MessageBubble', () => {
  test('hiển thị nội dung, người gửi, trả lời và trạng thái đã đọc', async () => {
    const { getByText, getAllByText } = await renderWithTheme(
      <MessageBubble message={message} isMine showSender isRead replyTo={replied} />,
    );

    expect(getByText('Mai họp lúc 9h nhé')).toBeTruthy();
    expect(getAllByText('An')).toHaveLength(2);
    expect(getByText('Chốt lịch họp')).toBeTruthy();
    expect(getByText('Đã đọc')).toBeTruthy();
  });

  test('hiện tên cả ở tin của mình theo bố cục cùng căn trái', async () => {
    const { getByText } = await renderWithTheme(
      <MessageBubble message={message} isMine />,
    );

    expect(getByText('An')).toBeTruthy();
  });
  test('card bot không cần senderId và mở đúng liên kết đã cấu hình', async () => {
    const onUrl=jest.fn();
    const bot:MessageDto={...message,senderId:null,senderName:'Trợ lý lịch',kind:'BOT_EVENT',replyToId:null,
      botEvent:{eventTitle:'Họp tuần',eventBody:'Chuẩn bị cập nhật',eventUrl:'https://zoom.us/j/123',eventAt:'2027-01-04T13:00:00Z',timezone:'Asia/Ho_Chi_Minh',ruleId:'rule',occurrenceId:'occ'}};
    const screen=await renderWithTheme(<MessageBubble message={bot} isMine={false} onUrl={onUrl}/>);
    expect(screen.getByText('Họp tuần')).toBeTruthy();
    expect(screen.getByText('BOT')).toBeTruthy();
    await fireEvent.press(screen.getByText('Mở liên kết'));
    expect(onUrl).toHaveBeenCalledWith('https://zoom.us/j/123');
  });

  test('tô màu mention và mở task card', async () => {
    const onTask = jest.fn();
    const mentioned: MessageDto = {
      ...message,
      content: '@everyone xem @Họp tuần',
      mentions: { everyone: true, users: [], tasks: [{ id: 't1', title: 'Họp tuần', status: 'DOING' }] },
    };
    const screen = await renderWithTheme(<MessageBubble message={mentioned} isMine={false} onTask={onTask} />);
    expect(screen.getByText('@everyone')).toBeTruthy();
    expect(screen.getByText('Họp tuần')).toBeTruthy();
    await fireEvent.press(screen.getByText('Họp tuần'));
    expect(onTask).toHaveBeenCalledWith('t1');
  });

});
