// Reexport the native module. On web, it will be resolved to ExpoNfcModule.web.ts
// and on native platforms to ExpoNfcModule.ts
export { default } from './ExpoNfcModule';
export * from './ExpoNfc.types';
