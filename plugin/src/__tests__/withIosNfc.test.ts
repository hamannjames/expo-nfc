import {
    mergeNfcInfoPlist,
    mergeNfcEntitlements,
    DEFAULT_NFC_PERMISSION,
    NFC_READER_SESSION_FORMATS,
} from '../withIosNfc';

import { describe, it, expect } from '@jest/globals';

describe('mergeNfcInfoPlist', () => {
    it.each([
        {
            name: 'uses the default permission',
            existing: undefined,
            custom: undefined,
            expected: DEFAULT_NFC_PERMISSION,
        },
        {
            name: 'preserves an existing permission',
            existing: 'Existing permission',
            custom: undefined,
            expected: 'Existing permission',
        },
        {
            name: 'uses a custom permission',
            existing: undefined,
            custom: 'Custom permission',
            expected: 'Custom permission',
        },
        {
            name: 'prioritizes a custom permission',
            existing: 'Existing permission',
            custom: 'Custom permission',
            expected: 'Custom permission',
        },
    ])('$name', ({ existing, custom, expected }) => {
        const plist = existing === undefined
            ? {}
            : { NFCReaderUsageDescription: existing };

        const result = mergeNfcInfoPlist(plist, custom);

        expect(result.NFCReaderUsageDescription)
            .toBe(expected);
    });
})

describe('mergeNfcEntitlements', () => {
    it.each([
        {
            existing: [],
            expected: ['TAG'],
        },
        {
            existing: ['NDEF'],
            expected: ['NDEF', 'TAG'],
        },
        {
            existing: ['TAG'],
            expected: ['TAG'],
        },
        {
            existing: ['NDEF', 'TAG'],
            expected: ['NDEF', 'TAG'],
        },
        {
            existing: ['TAG', 'TAG'],
            expected: ['TAG'],
        },
    ])(
        'merges $existing into $expected',
        ({ existing, expected }) => {
            const result = mergeNfcEntitlements({
                [NFC_READER_SESSION_FORMATS]: existing,
            });

            expect(result[NFC_READER_SESSION_FORMATS])
                .toEqual(expected);
        }
    );

    it('adds formats when no entitlement exists', () => {
        const result = mergeNfcEntitlements({});

        expect(result[NFC_READER_SESSION_FORMATS])
            .toEqual(['TAG']);
    });
});

it('preserves unrelated entitlements', () => {
    const original = {
        'aps-environment': 'production',
    };

    const result = mergeNfcEntitlements(original);

    expect(result['aps-environment'])
        .toBe('production');
});

it('does not mutate existing reader formats', () => {
    const original = {
        [NFC_READER_SESSION_FORMATS]: ['NDEF'],
    };

    mergeNfcEntitlements(original);

    expect(original).toEqual({
        [NFC_READER_SESSION_FORMATS]: ['NDEF'],
    });
});

it('is idempotent', () => {
    const first = mergeNfcEntitlements({});
    const second = mergeNfcEntitlements(first);

    expect(second).toEqual(first);
});