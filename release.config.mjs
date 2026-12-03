const isDryRun = process.env.SEMANTIC_RELEASE_DRY_RUN === 'true';

const conventionalConfig = {
  preset: 'conventionalcommits',
  parserOpts: {
    mergePattern: null,
  },
};

const plugins = [
  ['@semantic-release/commit-analyzer', conventionalConfig],
  ['@semantic-release/release-notes-generator', conventionalConfig],
  isDryRun
    ? [
        '@semantic-release/exec',
        {
          verifyReleaseCmd:
            'node -e "const fs=require(\'node:fs\'),os=require(\'node:os\'),path=require(\'node:path\');fs.writeFileSync(path.join(process.env.RUNNER_TEMP||os.tmpdir(),\'release-prediction.json\'),JSON.stringify({type:process.argv[1],version:process.argv[2],lastVersion:process.argv[3]}));" "${nextRelease.type}" "${nextRelease.version}" "${lastRelease.version || ""}"',
        },
      ]
    : [
        '@semantic-release/exec',
        {
          prepareCmd:
            'mkdir -p dist && ./gradlew :framework:assembleRelease --console=plain && cp framework/build/outputs/aar/framework-release.aar "dist/apcoding-ble-framework-${nextRelease.version}.aar"',
        },
      ],
];

if (!isDryRun) {
  plugins.push([
    '@semantic-release/github',
    {
      assets: [
        {
          path: 'dist/*.aar',
          label: 'APCoding BLE Framework AAR',
        },
      ],
    },
  ]);
}

export default {
  branches: ['main'],
  tagFormat: 'v${version}',
  ...(isDryRun ? { repositoryUrl: `file://${process.cwd()}` } : {}),
  plugins,
};
