type ButtonVariant = 'primary' | 'secondary' | 'text' | 'icon' | 'calendar' | 'nav'

export function buttonStyles(variant: ButtonVariant = 'secondary', extra = '') {
  return ['ui-button', 'ui-button--' + variant, extra].filter(Boolean).join(' ')
}
