const c = n => `hsl(var(--${n}))`;
export default { content: ['./index.html', './src/**/*.tsx'], theme: { extend: {
  colors: { border: c('border'), input: c('input'), ring: c('ring'), background: c('background'), foreground: c('foreground'),
    primary: { DEFAULT: c('primary'), foreground: c('primary-foreground') }, secondary: { DEFAULT: c('secondary'), foreground: c('secondary-foreground') },
    destructive: { DEFAULT: c('destructive'), foreground: c('destructive-foreground') }, muted: { DEFAULT: c('muted'), foreground: c('muted-foreground') },
    accent: { DEFAULT: c('accent'), foreground: c('accent-foreground') }, card: { DEFAULT: c('card'), foreground: c('card-foreground') } },
  borderRadius: { lg: 'var(--radius)', md: 'calc(var(--radius) - 2px)', sm: 'calc(var(--radius) - 4px)' } } } };
