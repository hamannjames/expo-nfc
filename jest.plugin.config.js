module.exports = {
    displayName: 'config-plugin',
    preset: 'ts-jest',
    testEnvironment: 'node',
    roots: ['<rootDir>/plugin/src'],
    testMatch: ['**/*.test.ts'],
    transform: {
        '^.+\\.tsx?$': [
            'ts-jest',
            {
                tsconfig: '<rootDir>/plugin/tsconfig.json',
            },
        ],
    },
};