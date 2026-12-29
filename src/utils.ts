import * as types from './ExpoNfc.types';

export const createTextRecord = (text: string, language: string = 'en'): types.NdefRecord => {
    const encoder = new TextEncoder();

    const languageBytes = encoder.encode(language);
    const textBytes = encoder.encode(text);

    if (languageBytes.length > 63) {
        throw new Error("Language code is too long.");
    }

    return {
        tnf: types.NdefTnf.WellKnown,
        type: [0x54],
        id: [],
        payload: [
            languageBytes.length,
            ...languageBytes,
            ...textBytes
        ]
    };
};