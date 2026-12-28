import {
    ConfigPlugin,
    withInfoPlist,
    withEntitlementsPlist,
} from 'expo/config-plugins';

export type IosNfcProps = {
    nfcPermission?: string;
};

export const withIosNfc: ConfigPlugin<IosNfcProps> = (
    config,
    { nfcPermission = 'Allow this app to scan NFC tags.' } = {}
) => {
    config = withInfoPlist(config, (config) => {
        config.modResults.NFCReaderUsageDescription = nfcPermission;

        return config;
    });

    config = withEntitlementsPlist(config, (config) => {
        config.modResults[
            'com.apple.developer.nfc.readersession.formats'
        ] = ['TAG'];

        return config;
    });

    return config;
};