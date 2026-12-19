import js from "@eslint/js";

export default [
  { ignores: ["build/", "node_modules/"] },
  js.configs.recommended,
  {
    files: ["src/main/resources/static/**/*.js"],
    languageOptions: {
      sourceType: "script",
      globals: { document: "readonly", window: "readonly" },
    },
    rules: {
      complexity: ["error", 10],
    },
  },
];
