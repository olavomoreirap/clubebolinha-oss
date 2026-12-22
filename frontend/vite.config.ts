import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { readFile, rename, writeFile } from 'node:fs/promises'
import { defineConfig, type Plugin } from 'vite'

// A Vercel serve arquivo antes de rewrite: sem index.html na saída, o vercel.json decide o que "/" abre.
// As metas de compartilhamento pedem endereço absoluto: PUBLIC_URL, se definida no build, troca o endereço local.
const appHtml: Plugin = {
  name: 'app-html',
  apply: 'build',
  closeBundle: async () => {
    await rename('dist/index.html', 'dist/app.html')
    const site = process.env.PUBLIC_URL?.replace(/\/+$/, '')
    if (!site) return
    for (const file of ['dist/app.html', 'dist/landing/index.html']) {
      await writeFile(file, (await readFile(file, 'utf8')).replaceAll('http://localhost:5173', site))
    }
  },
}

export default defineConfig({
  plugins: [react(), tailwindcss(), appHtml],
  server: {
    port: 5173,
    proxy: {
      '/api': process.env.VITE_API_PROXY ?? 'http://localhost:8080',
    },
  },
})
