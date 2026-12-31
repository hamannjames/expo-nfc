import {
    ConfigPlugin,
    withInfoPlist,
    withEntitlementsPlist,
    InfoPlist,
} from 'expo/config-plugins';

export type IosNfcProps = {
    nfcPermission?: string;
};

export const DEFAULT_NFC_PERMISSION =
    'Allow this app to scan NFC tags.';

export const NFC_READER_SESSION_FORMATS =
    'com.apple.developer.nfc.readersession.formats';

export function mergeNfcInfoPlist(
    plist: InfoPlist,
    nfcPermission?: string
): InfoPlist {
    return {
        ...plist,
        NFCReaderUsageDescription:
            nfcPermission ??
            plist.NFCReaderUsageDescription ??
            DEFAULT_NFC_PERMISSION,
    };
}

export function mergeNfcEntitlements(
    entitlements: InfoPlist
): InfoPlist {
    const existingFormats =
        entitlements[NFC_READER_SESSION_FORMATS];

    const formats = Array.isArray(existingFormats)
        ? existingFormats
        : [];

    return {
        ...entitlements,
        [NFC_READER_SESSION_FORMATS]: [
            ...new Set([...formats, 'TAG']),
        ],
    };
}

export const withIosNfc: ConfigPlugin<IosNfcProps> = (
    config,
    { nfcPermission } = {}
) => {
    config = withInfoPlist(config, (config) => {
        config.modResults = mergeNfcInfoPlist(
            config.modResults,
            nfcPermission
        );

        return config;
    });


    config = withEntitlementsPlist(config, (config) => {
        config.modResults = mergeNfcEntitlements(
            config.modResults
        );

        return config;
    });

    return config;
};