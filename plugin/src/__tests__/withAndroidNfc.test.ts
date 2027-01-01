import {
    Manifest,
    mergeNfcFeature,
    mergeNfcPermission,
    NFC_PERMISSION,
    NFC_FEATURE,
} from '../withAndroidNfc';

import { describe, it, expect } from '@jest/globals';

const createManifest = (
    overrides: Partial<Manifest> = {}
): Manifest => ({
    $: {
        'xmlns:android': 'http://schemas.android.com/apk/res/android',
    },
    queries: [],
    ...overrides,
});

const createPermission = (name: string) => ({
    $: {
        'android:name': name,
    },
});

const createFeature = (name: string, required = false) => ({
    $: {
        'android:name': name,
        'android:required': required ? 'true' : 'false',
    },
});

describe('mergeNfcPermission', () => {
    it('adds NFC permission when no permissions exist', () => {
        const result = mergeNfcPermission(createManifest());

        expect(result['uses-permission']).toEqual([
            createPermission(NFC_PERMISSION),
        ]);
    });

    it('adds NFC permission to an empty permissions array', () => {
        const manifest = createManifest({
            'uses-permission': [],
        });

        const result = mergeNfcPermission(manifest);

        expect(result['uses-permission']).toEqual([
            createPermission(NFC_PERMISSION),
        ]);
    });

    it('preserves existing permissions', () => {
        const camera = createPermission('android.permission.CAMERA');
        const internet = createPermission('android.permission.INTERNET');

        const manifest = createManifest({
            'uses-permission': [camera, internet],
        });

        const result = mergeNfcPermission(manifest);

        expect(result['uses-permission']).toEqual([
            camera,
            internet,
            createPermission(NFC_PERMISSION),
        ]);
    });

    it('does not duplicate an existing NFC permission', () => {
        const manifest = createManifest({
            'uses-permission': [
                createPermission(NFC_PERMISSION),
            ],
        });

        const result = mergeNfcPermission(manifest);

        expect(result['uses-permission']).toEqual([
            createPermission(NFC_PERMISSION),
        ]);
    });

    it('preserves existing permission attributes', () => {
        const permission = {
            $: {
                'android:name': NFC_PERMISSION,
                'android:maxSdkVersion': '35',
            },
        };

        const manifest = createManifest({
            'uses-permission': [permission],
        });

        const result = mergeNfcPermission(manifest);

        expect(result['uses-permission']).toEqual([
            permission,
        ]);
    });

    it('does not mutate the original manifest', () => {
        const manifest = createManifest({
            'uses-permission': [
                createPermission('android.permission.CAMERA'),
            ],
        });

        const original = JSON.parse(JSON.stringify(manifest));

        mergeNfcPermission(manifest);

        expect(manifest).toStrictEqual(original);
    });

    it('is idempotent', () => {
        const first = mergeNfcPermission(createManifest());
        const second = mergeNfcPermission(first);

        expect(second).toStrictEqual(first);
    });
});

describe('Android NFC manifest transformations', () => {
    it('adds both NFC permission and feature', () => {
        const result = mergeNfcFeature(
            mergeNfcPermission(createManifest()),
            true
        );

        expect(result['uses-permission']).toEqual([
            createPermission(NFC_PERMISSION),
        ]);

        expect(result['uses-feature']).toEqual([
            createFeature(NFC_FEATURE, true),
        ]);
    });

    it('preserves unrelated manifest properties', () => {
        const manifest = createManifest({
            $: {
                'xmlns:android':
                    'http://schemas.android.com/apk/res/android',
                package: 'com.example.app',
            },
        });

        const result = mergeNfcFeature(
            mergeNfcPermission(manifest)
        );

        expect(result).toStrictEqual({
            ...manifest,
            'uses-permission': [
                createPermission(NFC_PERMISSION),
            ],
            'uses-feature': [
                createFeature(NFC_FEATURE, false),
            ],
        });
    });

    it('does not mutate the original manifest', () => {
        const manifest = createManifest();
        const original = JSON.parse(JSON.stringify(manifest));

        mergeNfcFeature(mergeNfcPermission(manifest));

        expect(manifest).toStrictEqual(original);
    });

    it('is idempotent when both transformations are applied', () => {
        const apply = (manifest: Manifest) =>
            mergeNfcFeature(
                mergeNfcPermission(manifest),
                true
            );

        const first = apply(createManifest());
        const second = apply(first);

        expect(second).toStrictEqual(first);
    });

    it('allows required to change across successive applications', () => {
        const first = mergeNfcFeature(
            mergeNfcPermission(createManifest()),
            true
        );

        const second = mergeNfcFeature(
            mergeNfcPermission(first),
            false
        );

        expect(second['uses-permission']).toEqual([
            createPermission(NFC_PERMISSION),
        ]);

        expect(second['uses-feature']).toEqual([
            createFeature(NFC_FEATURE, false),
        ]);
    });
});