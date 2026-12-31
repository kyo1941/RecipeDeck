'use strict';

const OPTIONS_WITH_VALUE = new Set(['-C', '-c', '-o', '--push-option', '--repo', '--receive-pack', '--exec', '--recurse-submodules']);

function readRefspecs(refspecs) {
  return refspecs.flatMap((refspec, index) => {
    if (refspec === 'tag' && index + 1 < refspecs.length) {
      return [];
    }
    const [, sign, source, destination = source] = refspec.match(/^(\+?)([^:]*)(?::([^]*))?$/) ?? [];
    return [{
      destination: refspecs[index - 1] === 'tag' ? `refs/tags/${destination}` : destination,
      isForced: sign === '+',
      isDeleted: source === '' && destination !== '',
    }];
  });
}

function readPush({ program, args: [action, ...args] }) {
  if (program !== 'git' || action !== 'push') {
    return undefined;
  }
  const words = args.filter((_, index) => !OPTIONS_WITH_VALUE.has(args[index - 1]));
  const options = words.filter((word) => word.startsWith('-'));
  const [, ...refspecs] = words.filter((word) => !word.startsWith('-'));
  const refs = readRefspecs(refspecs);
  const isMirror = options.includes('--mirror');
  return {
    destinations: refs.map(({ destination }) => destination),
    isForced: isMirror || refs.some((ref) => ref.isForced) || options.some((option) => /^(?:--force|-[a-z]*f)/.test(option)),
    isDeleting: isMirror || refs.some((ref) => ref.isDeleted) || options.some((option) => /^(?:--delete|-[a-z]*d)/.test(option)),
    sendsAllTags: isMirror || options.includes('--tags') || options.includes('--follow-tags'),
  };
}

module.exports = { readPush };
