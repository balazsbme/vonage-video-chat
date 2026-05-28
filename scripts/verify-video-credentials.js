#!/usr/bin/env node

const fs = require('node:fs');
const path = require('node:path');
const { Auth } = require('@vonage/auth');
const { Video } = require('@vonage/video');

const VALID_ROLES = ['subscriber', 'publisher', 'moderator'];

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
  node scripts/verify-video-credentials.js [options]

Checks:
  --check sanity|session|token|consistency|all
                                  Default: all

Credential sources:
  --credentials-json PATH         JSON file with applicationId/sessionId/token
  --application-id APP_ID
  --session-id SESSION_ID
  --token TOKEN

Private key sources:
  --private-key /absolute/path/to/private.key
  --private-key-path /absolute/path/to/private.key

Token options:
  --role subscriber|publisher|moderator
                                  Default: publisher
  --expire-time UNIX_SECONDS      Optional token expiry override
  --data STRING                   Optional token connection data

Other:
  --json                          Print JSON only

Environment alternatives:
  VONAGE_APPLICATION_ID
  VONAGE_PRIVATE_KEY_PATH
  VONAGE_PRIVATE_KEY
`);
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

function decodeJwtPayload(token) {
  if (!token) {
    return null;
  }

  const parts = token.split('.');
  if (parts.length !== 3) {
    throw new Error('Token does not look like a JWT.');
  }

  return JSON.parse(Buffer.from(parts[1], 'base64url').toString('utf8'));
}

function normalizeCheck(rawValue) {
  const normalized = (rawValue || 'all').trim().toLowerCase();
  const validChecks = ['sanity', 'session', 'token', 'consistency', 'all'];
  if (!validChecks.includes(normalized)) {
    throw new Error(`Invalid --check value "${rawValue}". Expected one of: ${validChecks.join(', ')}`);
  }

  return normalized;
}

function normalizeRole(rawValue) {
  const normalized = (rawValue || 'publisher').trim().toLowerCase();
  if (!VALID_ROLES.includes(normalized)) {
    throw new Error(`Invalid role "${rawValue}". Expected one of: ${VALID_ROLES.join(', ')}`);
  }

  return normalized;
}

function readCredentialsJson(rawPath) {
  if (!rawPath) {
    return {};
  }

  const resolvedPath = path.resolve(rawPath);
  return JSON.parse(fs.readFileSync(resolvedPath, 'utf8'));
}

function buildTokenOptions(args) {
  const options = {
    role: normalizeRole(args.role),
  };

  if (args['expire-time']) {
    options.expireTime = Number(args['expire-time']);
  }

  if (args.data) {
    options.data = args.data;
  }

  return options;
}

function basicSanityChecks({ applicationId, sessionId, token, privateKeySource }) {
  const findings = [];

  if (!applicationId) {
    findings.push('Missing application ID.');
  } else if (!/^[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(applicationId)) {
    findings.push('Application ID is not a UUID.');
  }

  if (sessionId && !/^[12]_/.test(sessionId)) {
    findings.push('Session ID does not have the expected Vonage Video prefix.');
  }

  if (token) {
    try {
      decodeJwtPayload(token);
    } catch (error) {
      findings.push(error.message);
    }
  }

  if (privateKeySource && typeof privateKeySource === 'string' && !privateKeySource.includes('BEGIN')) {
    findings.push(`Private key path resolved: ${privateKeySource}`);
  }

  return findings;
}

function verifyConsistency({ applicationId, sessionId, token }) {
  if (!applicationId || !sessionId || !token) {
    throw new Error('Consistency check requires application ID, session ID, and token.');
  }

  const payload = decodeJwtPayload(token);
  const nowSeconds = Math.floor(Date.now() / 1000);
  const findings = [];

  if (payload.application_id !== applicationId) {
    findings.push(`Token application_id mismatch: token=${payload.application_id} input=${applicationId}`);
  }

  if (payload.session_id !== sessionId) {
    findings.push(`Token session_id mismatch: token=${payload.session_id} input=${sessionId}`);
  }

  if (typeof payload.exp === 'number' && payload.exp <= nowSeconds) {
    findings.push(`Token expired at ${new Date(payload.exp * 1000).toISOString()}`);
  }

  if (payload.role && !VALID_ROLES.includes(String(payload.role).toLowerCase())) {
    findings.push(`Unexpected token role: ${payload.role}`);
  }

  return {
    ok: findings.length === 0,
    findings,
    payload,
  };
}

function createVideoClient(applicationId, privateKeyInput) {
  if (!applicationId || !privateKeyInput) {
    throw new Error('Application ID and private key are required for server-side checks.');
  }

  const privateKeySource = resolvePrivateKeySource(privateKeyInput);
  const credentials = new Auth({
    applicationId,
    privateKey: privateKeySource,
  });

  return {
    video: new Video(credentials),
    privateKeySource,
  };
}

async function run() {
  const args = parseArgs(process.argv.slice(2));
  if (args.help === 'true' || args.h === 'true') {
    printUsage();
    process.exit(0);
  }

  const suppliedJson = readCredentialsJson(args['credentials-json']);
  const applicationId =
    args['application-id'] ||
    suppliedJson.applicationId ||
    process.env.VONAGE_APPLICATION_ID;
  const sessionId =
    args['session-id'] ||
    suppliedJson.sessionId;
  const token =
    args.token ||
    suppliedJson.token;
  const privateKeyInput =
    args['private-key'] ||
    args['private-key-path'] ||
    process.env.VONAGE_PRIVATE_KEY_PATH ||
    process.env.VONAGE_PRIVATE_KEY;
  const check = normalizeCheck(args.check);

  let privateKeySource = null;
  if (privateKeyInput) {
    privateKeySource = resolvePrivateKeySource(privateKeyInput);
  }

  const result = {
    check,
    input: {
      applicationId: applicationId || null,
      hasSessionId: Boolean(sessionId),
      hasToken: Boolean(token),
      hasPrivateKey: Boolean(privateKeyInput),
    },
    sanity: null,
    createdSession: null,
    generatedToken: null,
    consistency: null,
  };

  const sanityFindings = basicSanityChecks({
    applicationId,
    sessionId,
    token,
    privateKeySource,
  });
  result.sanity = {
    ok: !sanityFindings.some((item) => item.startsWith('Missing') || item.includes('not a UUID') || item.includes('does not look like a JWT')),
    findings: sanityFindings,
  };

  let video = null;
  if (['session', 'token', 'all'].includes(check)) {
    const created = createVideoClient(applicationId, privateKeyInput);
    video = created.video;
    privateKeySource = created.privateKeySource;
    result.input.privateKeySource = privateKeySource.includes('BEGIN') ? '[inline private key]' : privateKeySource;
  }

  if (['session', 'all'].includes(check)) {
    const createdSession = await video.createSession({
      mediaMode: 'routed',
      archiveMode: 'manual',
    });
    result.createdSession = {
      sessionId: createdSession.sessionId,
      mediaMode: createdSession.mediaMode,
      archiveMode: createdSession.archiveMode,
      location: createdSession.location,
    };
  }

  if (['token', 'all'].includes(check)) {
    const targetSessionId = sessionId || result.createdSession?.sessionId;
    if (!targetSessionId) {
      throw new Error('Token generation requires a session ID or a prior session creation step.');
    }

    const generatedToken = video.generateClientToken(targetSessionId, buildTokenOptions(args));
    result.generatedToken = {
      sessionId: targetSessionId,
      token: generatedToken,
    };

    if (!result.consistency) {
      result.consistency = verifyConsistency({
        applicationId,
        sessionId: targetSessionId,
        token: generatedToken,
      });
    }
  }

  if (['consistency', 'all'].includes(check) && !result.consistency && applicationId && sessionId && token) {
    result.consistency = verifyConsistency({ applicationId, sessionId, token });
  }

  if (args.json === 'true') {
    process.stdout.write(`${JSON.stringify(result, null, 2)}\n`);
    return;
  }

  console.log(`check: ${result.check}`);
  console.log(`applicationId: ${applicationId || '[missing]'}`);
  console.log(`sessionId supplied: ${sessionId ? 'yes' : 'no'}`);
  console.log(`token supplied: ${token ? 'yes' : 'no'}`);
  console.log(`private key supplied: ${privateKeyInput ? 'yes' : 'no'}`);

  console.log('\nSanity');
  console.log(`  ok: ${result.sanity.ok}`);
  if (result.sanity.findings.length === 0) {
    console.log('  findings: none');
  } else {
    for (const finding of result.sanity.findings) {
      console.log(`  - ${finding}`);
    }
  }

  if (result.createdSession) {
    console.log('\nSession creation');
    console.log(`  sessionId: ${result.createdSession.sessionId}`);
    console.log(`  mediaMode: ${result.createdSession.mediaMode}`);
    console.log(`  archiveMode: ${result.createdSession.archiveMode}`);
  }

  if (result.generatedToken) {
    console.log('\nToken generation');
    console.log(`  sessionId: ${result.generatedToken.sessionId}`);
    console.log(`  token: ${result.generatedToken.token}`);
  }

  if (result.consistency) {
    console.log('\nConsistency');
    console.log(`  ok: ${result.consistency.ok}`);
    if (result.consistency.findings.length === 0) {
      console.log('  findings: none');
    } else {
      for (const finding of result.consistency.findings) {
        console.log(`  - ${finding}`);
      }
    }
    console.log(`  token role: ${result.consistency.payload.role || '[missing]'}`);
    console.log(`  token exp: ${result.consistency.payload.exp ? new Date(result.consistency.payload.exp * 1000).toISOString() : '[missing]'}`);
  }
}

run().catch((error) => {
  console.error(error.message);
  process.exit(1);
});
