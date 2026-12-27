import { registerWebModule, NativeModule } from 'expo';

// ExpoNfcModule is not available on the web platform.
class ExpoNfcModule extends NativeModule<{}> {}

export default registerWebModule(ExpoNfcModule, 'ExpoNfcModule');
