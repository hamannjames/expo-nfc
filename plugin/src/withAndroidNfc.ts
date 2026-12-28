import {
    AndroidConfig,
    ConfigPlugin,
    withAndroidManifest,
} from 'expo/config-plugins';

export type AndroidNfcProps = {
    required?: boolean;
    enableTagIntent?: boolean;
};

export const withAndroidNfc: ConfigPlugin<AndroidNfcProps> = (
    config,
    {
        required = false,
        enableTagIntent = false,
    } = {},
) => {
    return withAndroidManifest(config, (config) => {
        const manifest = config.modResults.manifest;

        // NFC permission
        manifest['uses-permission'] ??= [];

        const hasPermission = manifest['uses-permission'].some(
            (permission) =>
                permission.$['android:name'] === 'android.permission.NFC',
        );

        if (!hasPermission) {
            manifest['uses-permission'].push({
                $: {
                    'android:name': 'android.permission.NFC',
                },
            });
        }

        // NFC hardware feature
        manifest['uses-feature'] ??= [];

        const existingFeature = manifest['uses-feature'].find(
            (feature) =>
                feature.$['android:name'] === 'android.hardware.nfc',
        );

        const requiredValue = required ? 'true' : 'false';

        if (existingFeature) {
            existingFeature.$['android:required'] = requiredValue;
        } else {
            manifest['uses-feature'].push({
                $: {
                    'android:name': 'android.hardware.nfc',
                    'android:required': requiredValue,
                },
            });
        }

        // NFC intent filter
        if (enableTagIntent) {
            const mainActivity =
                AndroidConfig.Manifest.getMainActivityOrThrow(
                    config.modResults,
                );

            mainActivity['intent-filter'] ??= [];

            const hasTagIntent = mainActivity['intent-filter'].some(
                (filter) =>
                    filter.action?.some(
                        (action) =>
                            action.$['android:name'] ===
                            'android.nfc.action.TAG_DISCOVERED',
                    ),
            );

            if (!hasTagIntent) {
                mainActivity['intent-filter'].push({
                    action: [
                        {
                            $: {
                                'android:name':
                                    'android.nfc.action.TAG_DISCOVERED',
                            },
                        },
                    ],
                    category: [
                        {
                            $: {
                                'android:name':
                                    'android.intent.category.DEFAULT',
                            },
                        },
                    ],
                });
            }
        }

        return config;
    });
};