// Reexport the native module. On web, it will be resolved to ExpoNfcModule.web.ts
// and on native platforms to ExpoNfcModule.ts
import ExpoNfcModule from './ExpoNfcModule';
import * as types from './ExpoNfc.types';
import { createTextRecord } from './utils';

export * from './ExpoNfc.types';

const ExpoNfc: types.ExpoNfcApi = {
    isSupported: () => ExpoNfcModule.isSupported(),
    isEnabled: () => ExpoNfcModule.isEnabled(),
    startSession: () => ExpoNfcModule.startSession(),
    stopSession: () => ExpoNfcModule.stopSession(),
    addListener: ExpoNfcModule.addListener.bind(ExpoNfcModule),
    writeNdef: (input: types.NdefWriteInput) => {
        const message: types.NdefMessage =
            typeof input === "string"
                ? { records: [createTextRecord(input)] }
                : input;

        return ExpoNfcModule.writeNdef(message);
    },
    createTextRecord,
}

export default ExpoNfc;
