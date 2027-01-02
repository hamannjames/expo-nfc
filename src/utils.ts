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

export const decodeTextRecord = (record: types.NdefRecord): string => {
    if (record.tnf !== types.NdefTnf.WellKnown || record.type.length !== 1 || record.type[0] !== 0x54) {
        throw new Error("Record is not a well-known text record.");
    }

    if (record.payload.length === 0) {
        throw new Error('Invalid text record payload.');
    }

    const status = record.payload[0];
    const languageLength = status & 0x3f;
    const isUtf16 = (status & 0x80) !== 0;
    const textOffset = 1 + languageLength;

    if (textOffset > record.payload.length) {
        throw new Error('Invalid text record payload.');
    }

    if (isUtf16) {
        throw new Error('UTF-16 text records are not yet supported.');
    }

    const textBytes = record.payload.slice(textOffset);

    return new TextDecoder('utf-8').decode(
        new Uint8Array(textBytes)
    );
};