import type { ButtonHTMLAttributes } from 'react'

type Variant = 'primary' | 'secondary' | 'ghost'
type Size = 'sm' | 'md'

const base = 'du-btn shrink-0 gap-2 rounded-[var(--radius-control)] font-medium shadow-none disabled:cursor-not-allowed disabled:opacity-50'
const variants: Record<Variant, string> = {
  primary: 'du-btn-primary',
  secondary: 'du-btn-outline border-rule bg-sheet text-ink hover:border-stamp/50 hover:bg-stamp-wash hover:text-stamp',
  ghost: 'du-btn-ghost text-stamp hover:bg-stamp-wash',
}
const sizes: Record<Size, string> = { sm: 'du-btn-sm h-9 min-h-9 px-3 text-sm', md: 'h-11 min-h-11 px-4 text-sm' }

export function buttonClass(variant: Variant = 'secondary', size: Size = 'md', extra = '') {
  return `${base} ${variants[variant]} ${sizes[size]} ${extra}`
}

/** Standard control button. 44px tall by default for comfortable touch targets. */
export function Button({ variant = 'secondary', size = 'md', className = '', type = 'button', ...rest }:
  ButtonHTMLAttributes<HTMLButtonElement> & { variant?: Variant; size?: Size }) {
  return <button type={type} className={buttonClass(variant, size, className)} {...rest} />
}
