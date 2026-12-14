import { projectSchema } from '../project';

describe('projectSchema', () => {
  test('nhận prompt AI trong giới hạn', () => {
    expect(projectSchema.safeParse({
      name: 'Dự án',
      description: 'Mô tả',
      aiPrompt: 'Trả lời ngắn gọn, tạo tối đa 4 việc con.',
    }).success).toBe(true);
  });

  test('từ chối prompt AI quá 4000 ký tự', () => {
    expect(projectSchema.safeParse({ name: 'Dự án', aiPrompt: 'a'.repeat(4001) }).success).toBe(false);
  });
});
