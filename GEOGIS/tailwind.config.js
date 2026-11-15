/** @type {import('tailwindcss').Config} */
export default {
  content: [
    "./index.html",
    "./src/**/*.{js,ts,jsx,tsx}",
  ],
  theme: {
    extend: {
      fontFamily: {
        sans: ['"Be Vietnam Pro"', 'Inter', '"Segoe UI"', 'system-ui', 'sans-serif'],
        mono: ['"JetBrains Mono"', 'ui-monospace', 'SFMono-Regular', 'Consolas', 'monospace'],
      },
      colors: {
        gis: {
          950: '#1A2432',
          900: '#202B3B',
          850: '#263347',
          800: '#2C3B52',
          750: '#34445C',
          700: '#3A4A64',
          600: '#465B78',
        },
        brand: {
          200: '#FDE68A',
          300: '#FCD34D',
          400: '#FBBF24',
          500: '#F59E0B',
          600: '#D97706',
          700: '#B45309',
        },
      },
      boxShadow: {
        'gis-panel': '0 14px 34px -6px rgba(2, 6, 23, 0.58), 0 0 0 1px rgba(251, 191, 36, 0.08)',
        'gis-brand': '0 8px 22px -3px rgba(245, 158, 11, 0.30)',
        'gis-blue': '0 6px 18px -2px rgba(245, 158, 11, 0.20)',
      },
    },
  },
  plugins: [],
}
