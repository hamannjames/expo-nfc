import { ConfigPlugin } from 'expo/config-plugins';
import { withAndroidNfc, AndroidNfcProps } from './withAndroidNfc';
import { withIosNfc, IosNfcProps } from './withIosNfc';

const withExpoNfc: ConfigPlugin<AndroidNfcProps & IosNfcProps> = (
    config,
    props,
) => {
    config = withAndroidNfc(config, props ?? {});
    config = withIosNfc(config, props ?? {});

    return config;
};

export default withExpoNfc;