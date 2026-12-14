import React from 'react';
import type { UseFormReturn } from 'react-hook-form';
import { ControlledField } from '@/components/ControlledField';
import type { ProjectForm as FormValues } from '@/schemas/project';
import { STR } from '@/utils/constants';
/** Cùng form cho tạo và sửa dự án, validation do schema project dùng chung. */
export function ProjectForm({ form }: { form: UseFormReturn<FormValues> }) {
  return <>
    <ControlledField control={form.control} name="name" label={STR.projects.name} error={form.formState.errors.name?.message} autoCapitalize="sentences" maxLength={100} leftIcon="folder-outline" />
    <ControlledField control={form.control} name="description" label={STR.projects.description} error={form.formState.errors.description?.message} multiline maxLength={1000} autoCapitalize="sentences" />
    <ControlledField control={form.control} name="aiPrompt" label={STR.projects.aiPrompt} helperText={STR.projects.aiPromptHint} error={form.formState.errors.aiPrompt?.message} multiline maxLength={4000} autoCapitalize="sentences" leftIcon="sparkles-outline" />
  </>;
}
