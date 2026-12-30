import { NativeModule, requireNativeModule } from 'expo';
import { ExpoNfcModuleEvents, ExpoNfcModuleInterface, NdefMessage } from './ExpoNfc.types';

declare class ExpoNfcModule extends NativeModule<ExpoNfcModuleEvents> implements ExpoNfcModuleInterface {
    startSession(): Promise<void>;
    stopSession(): Promise<void>;
    isSupported(): boolean;
    isEnabled(): boolean;
    isSessionActive(): boolean;
    writeNdef(payload: NdefMessage): Promise<void>;
    readNdef(): Promise<NdefMessage>;
}

export default requireNativeModule<ExpoNfcModule>('ExpoNfc');
