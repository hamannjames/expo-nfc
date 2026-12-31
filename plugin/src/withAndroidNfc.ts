import {
    AndroidConfig,
    ConfigPlugin,
    withAndroidManifest,
} from 'expo/config-plugins';

export type Manifest = AndroidConfig.Manifest.AndroidManifest['manifest'];

export type AndroidNfcProps = {
    required?: boolean;
};

export const NFC_PERMISSION = 'android.permission.NFC';
export const NFC_FEATURE = 'android.hardware.nfc';

export const mergeNfcPermission = (manifest: Manifest): Manifest => {
    const permissions = manifest['uses-permission'] ?? [];

    const hasPermission = permissions.some(
        (permission) =>
            permission.$['android:name'] === NFC_PERMISSION
    );

    if (hasPermission) {
        return manifest;
    }

    return {
        ...manifest,
        'uses-permission': [
            ...permissions,
            {
                $: {
                    'android:name': NFC_PERMISSION,
                },
            },
        ],
    };
};

export const mergeNfcFeature = (
    manifest: Manifest,
    required = false,
): Manifest => {
    const features = manifest['uses-feature'] ?? [];
    const requiredValue = required ? 'true' : 'false';

    const hasFeature = features.some(
        (feature) =>
            feature.$['android:name'] === NFC_FEATURE
    );

    return {
        ...manifest,
        'uses-feature': hasFeature
            ? features.map((feature) =>
                feature.$['android:name'] === NFC_FEATURE
                    ? {
                        ...feature,
                        $: {
                            ...feature.$,
                            'android:required': requiredValue,
                        },
                    }
                    : feature,
            )
            : [
                ...features,
                {
                    $: {
                        'android:name': NFC_FEATURE,
                        'android:required': requiredValue,
                    },
                },
            ],
    };
};

export const withAndroidNfc: ConfigPlugin<AndroidNfcProps> = (
    config,
    {
        required = false,
    } = {},
) => {
    return withAndroidManifest(config, (config) => {
        const manifest = config.modResults.manifest;

        config.modResults.manifest = mergeNfcFeature(
            mergeNfcPermission(manifest),
            required,
        );

        return config;
    });
};