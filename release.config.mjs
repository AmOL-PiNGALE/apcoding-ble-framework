import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';

const isDryRun = process.env.SEMANTIC_RELEASE_DRY_RUN === 'true';

const conventionalConfig = {
  preset: 'conventionalcommits',
  parserOpts: {
    mergePattern: null,
  },
};

const dryRunPredictionPlugin = {
  verifyRelease(_pluginConfig, context) {
    const { nextRelease, lastRelease } = context;
    const outPath = path.join(
      process.env.RUNNER_TEMP || os.tmpdir(),
      'release-prediction.json',
    );
    fs.writeFileSync(
      outPath,
      JSON.stringify({
        type: nextRelease.type,
        version: nextRelease.version,
        lastVersion: lastRelease?.version || '',
      }),
    );
  },
};

const plugins = [
  ['@semantic-release/commit-analyzer', conventionalConfig],
  ['@semantic-release/release-notes-generator', conventionalConfig],
  isDryRun
    ? dryRunPredictionPlugin
    : [
        '@semantic-release/github',
        {
          assets: [
            {
              path: 'framework/build/outputs/aar/framework-release.aar',
              name: 'apcoding-ble-framework-${nextRelease.version}.aar',
              label: 'APCoding BLE Framework AAR',
            },
          ],
        },
      ],
];

export default {
  branches: ['main'],
  tagFormat: 'v${version}',
  plugins,
};
