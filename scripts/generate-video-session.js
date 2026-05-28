#!/usr/bin/env node

const fs = require('node:fs');
const path = require('node:path');
const { Auth } = require('@vonage/auth');
const { Video } = require('@vonage/video');

function parseArgs(argv) {
  const args = {};
  for (let index = 0; index < argv.length; index += 1) {
    const current = argv[index];
    if (!current.startsWith('--')) {
      continue;
    }

    const key = current.slice(2);
    const next = argv[index + 1];
    if (!next || next.startsWith('--')) {
      args[key] = 'true';
      continue;
    }

    args[key] = next;
    index += 1;
  }
  return args;
}

function printUsage() {
  console.error(`Usage:
  node scripts/generate-video-session.js --application-id APP_ID --private-key /absolute/path/to/private.key [options]

Environment alternatives:
  VONAGE_APPLICATION_ID
  VONAGE_PRIVATE_KEY_PATH
  VONAGE_PRIVATE_KEY

Options:
  --media-mode routed|relayed       Default: routed
  --archive-mode manual|always      Default: manual
  --role subscriber|publisher|moderator
                                    Default: publisher
  --expire-time UNIX_SECONDS        Optional token expiry override
  --data STRING                     Optional token connection data
  --json                            Print JSON only
`);
}

function normalizeEnumOption(rawValue, validValues, optionName) {
  const normalized = (rawValue || '').trim().toLowerCase();
  if (!validValues.includes(normalized)) {
    throw new Error(
      `Invalid ${optionName}: "${rawValue}". Expected one of: ${validValues.join(', ')}`,
    );
  }

  return normalized;
}

function resolvePrivateKeySource(rawValue) {
  if (!rawValue) {
    return null;
  }

  if (rawValue.includes('BEGIN') || rawValue.includes('\n')) {
    return rawValue;
  }

  const candidatePath = path.resolve(rawValue);
  if (!fs.existsSync(candidatePath)) {
    throw new Error(`Private key path does not exist: ${candidatePath}`);
  }

  return candidatePath;
}

async function main() {
  const args = parseArgs(process.argv.slice(2));
  if (args.help === 'true' || args.h === 'true') {
    printUsage();
    process.exit(0);
  }

  const applicationId =
    args['application-id'] ||
    process.env.VONAGE_APPLICATION_ID;
  const privateKeyInput =
    args['private-key'] ||
    args['private-key-path'] ||
    process.env.VONAGE_PRIVATE_KEY_PATH ||
    process.env.VONAGE_PRIVATE_KEY;

  if (!applicationId || !privateKeyInput) {
    printUsage();
    throw new Error('Both application ID and private key input are required.');
  }

  const credentials = new Auth({
    applicationId,
    privateKey: resolvePrivateKeySource(privateKeyInput),
  });
  const video = new Video(credentials);

  const session = await video.createSession({
    mediaMode: normalizeEnumOption(args['media-mode'] || 'routed', ['routed', 'relayed'], 'media mode'),
    archiveMode: normalizeEnumOption(args['archive-mode'] || 'manual', ['manual', 'always'], 'archive mode'),
  });

  const tokenOptions = {};
  if (args.role) {
    tokenOptions.role = args.role;
  }
  if (args['expire-time']) {
    tokenOptions.expireTime = Number(args['expire-time']);
  }
  if (args.data) {
    tokenOptions.data = args.data;
  }

  const token = video.generateClientToken(session.sessionId, tokenOptions);
  const output = {
    applicationId,
    sessionId: session.sessionId,
    token,
    mediaMode: session.mediaMode,
    archiveMode: session.archiveMode,
    location: session.location,
  };

  if (args.json === 'true') {
    process.stdout.write(`${JSON.stringify(output, null, 2)}\n`);
    return;
  }

  console.log('Vonage Video credentials generated successfully.\n');
  console.log(`applicationId: ${output.applicationId}`);
  console.log(`sessionId: ${output.sessionId}`);
  console.log(`token: ${output.token}`);
  console.log(`mediaMode: ${output.mediaMode}`);
  console.log(`archiveMode: ${output.archiveMode}`);
  console.log(`location: ${output.location}`);
}

main().catch((error) => {
  console.error(error.message);
  process.exit(1);
});
