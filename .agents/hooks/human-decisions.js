'use strict';

const NUMBER = /#(\d+)/g;
const PULL_REQUEST = /(?:PR\s*)?#\d+(?:\s*（[^（）]*）)?/.source;
const SUBJECT = new RegExp(`${PULL_REQUEST}(?:\\s*(?:と|や|・|、|,)\\s*${PULL_REQUEST})*）?\\s*(は|も|を|の順|の|[：:])?`, 'g');
const PERMITTED = /も?(?:(?:よい|良い|いい|よろしい|大丈夫)(?:です|でしょう)か|構いませんか|問題(?:ない(?:です|でしょう)か|ありませんか))/.source;
const PLEASE = /(?:ください|下さい|いただけますか|もらえますか)/.source;
const MERGE_QUESTION = new RegExp([
  `マージ(?:まで進め|し)て${PERMITTED}`,
  'マージし(?:ます|ましょう)か',
].join('|'));
const MERGE_REQUEST = new RegExp([
  `マージしても?(?:よい|良い|いい)か.*(?:教えて|決めて|判断して|返事を?)${PLEASE}`,
  `(?:マージして(?:よ|良)ければ|マージに問題が?なければ).*(?:教えて|返して|返事を?)${PLEASE}`,
].join('|'));
const DIRECTION_QUESTION = new RegExp(`(?:進めて|(?<!ん)で)${PERMITTED}`);
const REVIEW_REQUEST = /(?:確認|レビュー|判断)を?お願い(?:し|いたし)ます/.source;
const DECISION_REQUEST = `(?:(?:決めて|選んで|判断して)|(?:よい|良い|いい)か.*教えて)${PLEASE}`;
const REQUESTS = {
  は: new RegExp(`${REVIEW_REQUEST}|${DECISION_REQUEST}|(?:見て|確認して)${PLEASE}`),
  を: new RegExp(`^(?:見て|確認して)(?:${PLEASE}|、.*${DECISION_REQUEST})`),
  の: new RegExp(`^(?:(?:マージ前の|最終)?${REVIEW_REQUEST}|返事を?${PLEASE})`),
};
const LATER = /たら|次第|てから|後(?:に|で)|そのとき|その時/;
const LIST_ITEM = /^\s*(?:[-*+]|\d+\.)\s/;

function readProse(reply) {
  return reply
    .replace(/^\s*(```|~~~)[^]*?^\s*\1/gm, '')
    .replace(/^\s*>.*$/gm, '')
    .replace(/`[^`\n]*`/g, '')
    .replace(/\[[^[\]\n]*\]\(https:\/\/github\.com\/[^\s()]+\/pull\/(\d+)[^\s()]*\)/g, 'PR #$1')
    .replace(/https:\/\/github\.com\/[^\s()]+\/pull\/(\d+)[^\s()、。]*/g, 'PR #$1')
    .replace(/\[([^[\]\n]*)\]\([^()\n]*\)/g, '$1')
    .replace(/「[^「」\n]*」/g, '')
    .replace(/\*\*/g, '')
    .replace(/issue\s*#\d+/gi, 'issue');
}

function listNumbers(text) {
  return [...new Set([...text.matchAll(NUMBER)].map(([, number]) => Number(number)))];
}

function findSubjects(sentence) {
  return [...sentence.matchAll(SUBJECT)]
    .filter(([, particle]) => particle)
    .map((match) => ({
      numbers: listNumbers(match[0]),
      particle: match[1],
      rest: sentence.slice(match.index + match[0].length).replace(/^[、\s]+/, ''),
    }));
}

function findMergeTargets(sentence, line, listedNumbers, repliedNumbers) {
  const subjects = findSubjects(sentence);
  const subject = subjects.findLast(({ particle }) => particle !== 'の') ?? subjects.at(-1);
  if (subject) {
    return subject.numbers;
  }
  if (/(?:次|以下)の/.test(sentence) && listedNumbers.length > 0) {
    return listedNumbers;
  }
  const mentioned = [listNumbers(sentence), listNumbers(line), repliedNumbers].find((numbers) => numbers.length > 0);
  return mentioned?.length === 1 ? mentioned : [];
}

function findReviewTargets(sentence) {
  const subject = findSubjects(sentence).at(-1);
  if (!subject) {
    return [];
  }
  const { numbers, particle, rest } = subject;
  const isTopic = ['は', 'も', '：', ':'].includes(particle);
  const asksDirection = isTopic && DIRECTION_QUESTION.test(rest);
  const asksReview = REQUESTS[isTopic ? 'は' : particle]?.test(rest) && !LATER.test(sentence);
  return asksDirection || asksReview ? numbers : [];
}

function findListAfter(lines, index) {
  const following = lines.slice(index + 1);
  const start = following.findIndex((line) => line.trim() !== '');
  const items = start === -1 ? [] : following.slice(start);
  const end = items.findIndex((line) => !LIST_ITEM.test(line));
  return items.slice(0, end === -1 ? undefined : end).join('\n');
}

function findAwaitedPullRequests(reply) {
  const prose = readProse(reply);
  const repliedNumbers = listNumbers(prose);
  const lines = prose.split('\n');
  const awaited = new Map();
  lines.forEach((line, index) => {
    for (const sentence of line.split(/(?<=[。？?！!])/)) {
      const asksMerge = MERGE_QUESTION.test(sentence) || (MERGE_REQUEST.test(sentence) && !LATER.test(sentence));
      const numbers = asksMerge
        ? findMergeTargets(sentence, line, listNumbers(findListAfter(lines, index)), repliedNumbers)
        : findReviewTargets(sentence);
      numbers.forEach((number) => awaited.set(number, { number, sentence: sentence.trim() }));
    }
  });
  return [...awaited.values()];
}

module.exports = { findAwaitedPullRequests };
