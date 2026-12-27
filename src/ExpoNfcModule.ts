import { NativeModule, requireNativeModule } from 'expo';

declare class ExpoNfcModule extends NativeModule<{}> {}

export default requireNativeModule<ExpoNfcModule>('ExpoNfc');
