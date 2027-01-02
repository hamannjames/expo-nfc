/// <reference types="jest" />

import { createTextRecord, decodeTextRecord } from '../utils';

describe('createTextRecord', () => {
    it('encodes ASCII text', () => {
        expect(createTextRecord('Hello')).toEqual({
            tnf: 1,
            type: [84],
            id: [],
            payload: [2, 101, 110, 72, 101, 108, 108, 111],
        });
    });

    it('encodes an empty string', () => {
        expect(createTextRecord('').payload).toEqual([
            2, 101, 110,
        ]);
    });

    it('encodes accented characters using UTF-8', () => {
        expect(createTextRecord('café').payload).toEqual([
            2, 101, 110, 99, 97, 102, 195, 169,
        ]);
    });

    it('encodes emoji using UTF-8', () => {
        expect(createTextRecord('😀').payload).toEqual([
            2, 101, 110, 240, 159, 152, 128,
        ]);
    });

    it('encodes Japanese characters using UTF-8', () => {
        expect(createTextRecord('日本').payload).toEqual([
            2, 101, 110, 230, 151, 165, 230, 156, 172,
        ]);
    });

    it('preserves whitespace', () => {
        expect(createTextRecord(' A\n').payload).toEqual([
            2, 101, 110, 32, 65, 10,
        ]);
    });

    it('creates independent records', () => {
        const first = createTextRecord('Hello');
        const second = createTextRecord('Hello');

        expect(first).toEqual(second);
        expect(first).not.toBe(second);
        expect(first.payload).not.toBe(second.payload);
    });
});

describe('decodeTextRecord - invalid record types', () => {
    it.each([
        { tnf: 2, type: [84] },
        { tnf: 1, type: [85] },
        { tnf: 1, type: [] },
        { tnf: 1, type: [84, 84] },
    ])('rejects invalid record type: %j', ({ tnf, type }) => {
        expect(() => decodeTextRecord({
            tnf,
            type,
            id: [],
            payload: [2, 101, 110, 72, 105],
        })).toThrow('Record is not a well-known text record.');
    });
});

describe('decodeTextRecord - malformed payloads', () => {
    it.each([
        { payload: [] },
        { payload: [2] },
        { payload: [2, 101] },
        { payload: [63, 101, 110, 72, 105] },
    ])('rejects malformed payload: $payload', ({ payload }) => {
        expect(() => decodeTextRecord({
            tnf: 1,
            type: [84],
            id: [],
            payload,
        })).toThrow('Invalid text record payload.');
    });

    it('accepts a valid payload containing no text', () => {
        expect(decodeTextRecord({
            tnf: 1,
            type: [84],
            id: [],
            payload: [2, 101, 110],
        })).toBe('');
    });
});

describe('decodeTextRecord - encoding formats', () => {
    it('rejects UTF-16 encoded text', () => {
        expect(() => decodeTextRecord({
            tnf: 1,
            type: [84],
            id: [],
            payload: [
                0x82,
                101, 110,
                0xFE, 0xFF,
                0x00, 0x48,
                0x00, 0x69,
            ],
        })).toThrow('UTF-16 text records are not yet supported.');
    });
});

describe('decodeTextRecord - invalid UTF-8', () => {
    it('replaces invalid UTF-8 bytes', () => {
        expect(decodeTextRecord({
            tnf: 1,
            type: [84],
            id: [],
            payload: [2, 101, 110, 0xFF],
        })).toBe('\uFFFD');
    });

    it('preserves valid text surrounding invalid bytes', () => {
        expect(decodeTextRecord({
            tnf: 1,
            type: [84],
            id: [],
            payload: [2, 101, 110, 65, 0xFF, 66],
        })).toBe('A\uFFFDB');
    });

    it('handles truncated multibyte sequences', () => {
        expect(decodeTextRecord({
            tnf: 1,
            type: [84],
            id: [],
            payload: [2, 101, 110, 0xE2, 0x82],
        })).toBe('\uFFFD');
    });
});

it('does not mutate the original record', () => {
    const record = {
        tnf: 1,
        type: [84],
        id: [],
        payload: [2, 101, 110, 72, 105],
    };

    const original = structuredClone(record);

    decodeTextRecord(record);

    expect(record).toEqual(original);
});