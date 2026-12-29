import { NativeModule, requireNativeModule } from 'expo';
import { ExpoNfcModuleEvents, NdefMessage } from './ExpoNfc.types';

declare class ExpoNfcModule extends NativeModule<ExpoNfcModuleEvents> {
    startSession(): Promise<void>;
    stopSession(): Promise<void>;
    isSupported(): boolean;
    isEnabled(): boolean;
    writeNdef(payload: NdefMessage): Promise<void>;
}

export default requireNativeModule<ExpoNfcModule>('ExpoNfc');
