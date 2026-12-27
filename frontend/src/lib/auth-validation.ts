import { z } from 'zod';

const PASSWORD_REGEX = /^(?=.*[a-z])(?=.*[A-Z])(?=.*\d)(?=.*[^a-zA-Z0-9]).{8,128}$/;
const PHONE_REGEX = /^\+?[0-9]{10,15}$/;

export const strongPasswordSchema = z
  .string()
  .min(8, 'Password must be at least 8 characters.')
  .max(128, 'Password must not exceed 128 characters.')
  .regex(
    PASSWORD_REGEX,
    'Password must include uppercase, lowercase, a number, and a special character.',
  );

export const loginSchema = z.object({
  email: z.string().trim().min(1, 'Email is required.').email('Enter a valid email address.'),
  password: z.string().min(1, 'Password is required.'),
});

const baseRegisterFields = {
  fullName: z
    .string()
    .trim()
    .min(2, 'Full name must be at least 2 characters.')
    .max(120, 'Full name must not exceed 120 characters.'),
  email: z
    .string()
    .trim()
    .min(1, 'Email is required.')
    .email('Enter a valid email address.')
    .max(255, 'Email must not exceed 255 characters.'),
  phoneNumber: z
    .string()
    .trim()
    .regex(PHONE_REGEX, 'Enter a valid phone number (10–15 digits, optional leading +).'),
  password: strongPasswordSchema,
  confirmPassword: z.string().min(1, 'Please confirm your password.'),
};

export const customerRegisterSchema = z
  .object(baseRegisterFields)
  .refine((data) => data.password === data.confirmPassword, {
    message: 'Passwords do not match.',
    path: ['confirmPassword'],
  });

export const riderRegisterSchema = customerRegisterSchema;

export const restaurantRegisterSchema = z
  .object({
    ...baseRegisterFields,
    restaurantName: z
      .string()
      .trim()
      .min(2, 'Restaurant name must be at least 2 characters.')
      .max(150, 'Restaurant name must not exceed 150 characters.'),
  })
  .refine((data) => data.password === data.confirmPassword, {
    message: 'Passwords do not match.',
    path: ['confirmPassword'],
  });

export const forgotPasswordSchema = z.object({
  email: z.string().trim().min(1, 'Email is required.').email('Enter a valid email address.'),
});

export const resetPasswordSchema = z
  .object({
    newPassword: strongPasswordSchema,
    confirmPassword: z.string().min(1, 'Please confirm your new password.'),
  })
  .refine((data) => data.newPassword === data.confirmPassword, {
    message: 'Passwords do not match.',
    path: ['confirmPassword'],
  });

export interface PasswordRuleCheck {
  id: string;
  label: string;
  passed: boolean;
}

export function evaluatePasswordStrength(password: string): {
  score: number;
  label: 'Weak' | 'Fair' | 'Good' | 'Strong';
  rules: PasswordRuleCheck[];
} {
  const rules: PasswordRuleCheck[] = [
    { id: 'length', label: 'At least 8 characters', passed: password.length >= 8 },
    { id: 'upper', label: 'One uppercase letter', passed: /[A-Z]/.test(password) },
    { id: 'lower', label: 'One lowercase letter', passed: /[a-z]/.test(password) },
    { id: 'number', label: 'One number', passed: /\d/.test(password) },
    { id: 'symbol', label: 'One special character', passed: /[^a-zA-Z0-9]/.test(password) },
  ];

  const passedCount = rules.filter((r) => r.passed).length;
  const label =
    passedCount <= 2 ? 'Weak' : passedCount === 3 ? 'Fair' : passedCount === 4 ? 'Good' : 'Strong';

  return { score: passedCount, label, rules };
}
