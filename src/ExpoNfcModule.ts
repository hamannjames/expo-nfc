import { NativeModule, requireNativeModule } from 'expo';
import { ExpoNfcModuleEvents } from './ExpoNfc.types';

declare class ExpoNfcModule extends NativeModule<ExpoNfcModuleEvents> {
    startSession(): Promise<void>;
    stopSession(): Promise<void>;
    isSupported(): boolean;
    isEnabled(): boolean;
}

export default requireNativeModule<ExpoNfcModule>('ExpoNfc');
