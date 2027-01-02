/// <reference types="jest" />

import 'expo-modules-core';

import { describe, expect, it } from '@jest/globals';

import ExpoNfc from '../index';
import ExpoNfcModule from '../ExpoNfcModule';
import { NdefMessage } from '../ExpoNfc.types';
import { createTextRecord, decodeTextRecord } from '../utils';

jest.mock('../ExpoNfcModule', () => ({
    __esModule: true,
    default: {
        isSupported: jest.fn(),
        isEnabled: jest.fn(),
        isSessionActive: jest.fn(),
        startSession: jest.fn(),
        stopSession: jest.fn(),
        writeNdef: jest.fn(),
        readNdef: jest.fn(),
        addListener: jest.fn(),
    },
}));

const nativeModule = jest.mocked(ExpoNfcModule);

beforeEach(() => {
    jest.resetAllMocks();
});

describe('NFC availability', () => {
    it.each([true, false])(
        'returns %s for isSupported',
        (value) => {
            nativeModule.isSupported.mockReturnValue(value);

            expect(ExpoNfc.isSupported()).toBe(value);
            expect(nativeModule.isSupported).toHaveBeenCalledTimes(1);
        }
    );

    it.each([true, false])(
        'returns %s for isEnabled',
        (value) => {
            nativeModule.isEnabled.mockReturnValue(value);

            expect(ExpoNfc.isEnabled()).toBe(value);
            expect(nativeModule.isEnabled).toHaveBeenCalledTimes(1);
        }
    );

    it.each([true, false])(
        'returns %s for isSessionActive',
        (value) => {
            nativeModule.isSessionActive.mockReturnValue(value);

            expect(ExpoNfc.isSessionActive()).toBe(value);
            expect(nativeModule.isSessionActive).toHaveBeenCalledTimes(1);
        }
    );
});

describe('NFC session management', () => {
    it('starts a session', async () => {
        nativeModule.startSession.mockResolvedValue(undefined);

        await expect(ExpoNfc.startSession()).resolves.toBeUndefined();

        expect(nativeModule.startSession).toHaveBeenCalledTimes(1);
    });

    it('propagates errors when starting a session', async () => {
        const error = new Error('Unable to start NFC session');

        nativeModule.startSession.mockRejectedValue(error);

        await expect(ExpoNfc.startSession()).rejects.toBe(error);
    });

    it('stops a session', async () => {
        nativeModule.stopSession.mockResolvedValue(undefined);

        await expect(ExpoNfc.stopSession()).resolves.toBeUndefined();

        expect(nativeModule.stopSession).toHaveBeenCalledTimes(1);
    });

    it('propagates errors when stopping a session', async () => {
        const error = new Error('Unable to stop NFC session');

        nativeModule.stopSession.mockRejectedValue(error);

        await expect(ExpoNfc.stopSession()).rejects.toBe(error);
    });
});

describe('NDEF writing', () => {
    it('converts a string into an NDEF message', async () => {
        nativeModule.writeNdef.mockResolvedValue(undefined);

        await ExpoNfc.writeNdef('Hello');

        expect(nativeModule.writeNdef).toHaveBeenCalledTimes(1);

        expect(nativeModule.writeNdef).toHaveBeenCalledWith({
            records: [ExpoNfc.createTextRecord('Hello')],
        });
    });

    it('passes an NDEF message directly to the native module', async () => {
        const message: NdefMessage = {
            records: [
                ExpoNfc.createTextRecord('Hello'),
                ExpoNfc.createTextRecord('World'),
            ],
        };

        nativeModule.writeNdef.mockResolvedValue(undefined);

        await ExpoNfc.writeNdef(message);

        expect(nativeModule.writeNdef).toHaveBeenCalledTimes(1);
        expect(nativeModule.writeNdef).toHaveBeenCalledWith(message);
        expect(nativeModule.writeNdef.mock.calls[0][0]).toBe(message);
    });

    it('resolves after a successful write', async () => {
        nativeModule.writeNdef.mockResolvedValue(undefined);

        await expect(
            ExpoNfc.writeNdef('Hello')
        ).resolves.toBeUndefined();
    });

    it('propagates native write errors', async () => {
        const error = new Error('Tag is not writable');

        nativeModule.writeNdef.mockRejectedValue(error);

        await expect(ExpoNfc.writeNdef('Hello')).rejects.toBe(error);
    });
});

describe('NDEF reading', () => {
    it('returns the message from the native module', async () => {
        const message: NdefMessage = {
            records: [ExpoNfc.createTextRecord('Hello')],
        };

        nativeModule.readNdef.mockResolvedValue(message);

        await expect(ExpoNfc.readNdef()).resolves.toBe(message);

        expect(nativeModule.readNdef).toHaveBeenCalledTimes(1);
    });

    it('returns a message containing no records', async () => {
        const message: NdefMessage = {
            records: [],
        };

        nativeModule.readNdef.mockResolvedValue(message);

        await expect(ExpoNfc.readNdef()).resolves.toEqual(message);
    });

    it('propagates native read errors', async () => {
        const error = new Error('Unable to read NFC tag');

        nativeModule.readNdef.mockRejectedValue(error);

        await expect(ExpoNfc.readNdef()).rejects.toBe(error);
    });
});

describe('NFC event listeners', () => {
    it('registers an event listener with the native module', () => {
        const callback = jest.fn();
        const subscription = {
            remove: jest.fn(),
        };

        nativeModule.addListener.mockReturnValue(subscription);

        const result = ExpoNfc.addListener(
            'onSessionStarted',
            callback
        );

        expect(nativeModule.addListener).toHaveBeenCalledWith(
            'onSessionStarted',
            callback
        );

        expect(result).toBe(subscription);
    });

    it('preserves the native module context', () => {
        nativeModule.addListener.mockReturnValue({
            remove: jest.fn(),
        });

        ExpoNfc.addListener('onSessionStarted', jest.fn());

        expect(nativeModule.addListener.mock.contexts[0])
            .toBe(ExpoNfcModule);
    });

    it('allows consumers to remove a subscription', () => {
        const remove = jest.fn();

        nativeModule.addListener.mockReturnValue({ remove });

        const subscription = ExpoNfc.addListener(
            'onSessionStarted',
            jest.fn()
        );

        subscription.remove();

        expect(remove).toHaveBeenCalledTimes(1);
    });
});

describe('decodeTextRecord', () => {
    it.each([
        ['Hello', [2, 101, 110, 72, 101, 108, 108, 111]],
        ['', [2, 101, 110]],
        ['café', [2, 101, 110, 99, 97, 102, 195, 169]],
        ['😀', [2, 101, 110, 240, 159, 152, 128]],
        ['日本', [2, 101, 110, 230, 151, 165, 230, 156, 172]],
        [' A\n', [2, 101, 110, 32, 65, 10]],
        // @ts-ignore
    ] as const)('decodes "%s"', (expected, payload) => {
        expect(decodeTextRecord({
            tnf: 1,
            type: [84],
            id: [],
            payload: [...payload],
        })).toBe(expected);
    });

    it('decodes a record with a different language code', () => {
        expect(decodeTextRecord({
            tnf: 1,
            type: [84],
            id: [],
            payload: [2, 102, 114, 72, 101, 108, 108, 111],
        })).toBe('Hello');
    });

    it('handles variable-length language codes', () => {
        expect(decodeTextRecord({
            tnf: 1,
            type: [84],
            id: [],
            payload: [
                5, 101, 110, 45, 85, 83,
                72, 101, 108, 108, 111,
            ],
        })).toBe('Hello');
    });
});

describe('NDEF text round trip', () => {
    it.each([
        '',
        'Hello World',
        'café',
        '日本語',
        '😀🚀',
        'Hello\nWorld\t!',
        '  Leading and trailing spaces  ',
        'a'.repeat(1024),
    ])('preserves text: "%s"', (text) => {
        expect(
            decodeTextRecord(createTextRecord(text))
        ).toBe(text);
    });
});