'use strict';

const OPTIONS_WITH_VALUE = new Set(['-C', '-c', '-o', '--push-option', '--repo', '--receive-pack', '--exec', '--recurse-submodules']);
const LONG_OPTIONS = [
  '--force', '--force-with-lease', '--force-if-includes', '--delete', '--mirror', '--tags', '--follow-tags',
  '--all', '--atomic', '--branches', '--dry-run', '--exec', '--ipv4', '--ipv6', '--porcelain', '--progress', '--prune', '--push-option',
  '--quiet', '--receive-pack', '--recurse-submodules', '--repo', '--set-upstream', '--signed', '--thin', '--verbose', '--verify',
];

// git は、長いオプションを途中まで書いた形も受け付ける。いくつかに当てはまる形は git がエラーにするので、どれに読んでもよい
function spellOutOption(word) {
  if (!/^--\w/.test(word)) {
    return word;
  }
  const [name] = word.split('=', 1);
  return (LONG_OPTIONS.find((option) => option.startsWith(name)) ?? name) + word.slice(name.length);
}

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
  const words = args.map(spellOutOption).filter((_, index, spelled) => !OPTIONS_WITH_VALUE.has(spelled[index - 1]));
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
