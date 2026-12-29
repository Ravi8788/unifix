import tailwindcss from "@tailwindcss/vite";
import react from "@vitejs/plugin-react";
import { defineConfig } from "vite";

export default defineConfig({
  plugins: [react(), tailwindcss()],
  server: {
    proxy: {
      "/.netlify/functions": {
        target: "https://unifix1.netlify.app",
        changeOrigin: true,
      },
    },
  },
});
