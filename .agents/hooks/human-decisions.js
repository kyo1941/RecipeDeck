'use strict';

const REPOSITORY = 'kyo1941/RecipeDeck';
const MENTION = /(?:[\w.-]{1,39}\/[\w.-]{1,100})?#\d+/.source;
const SUBJECT = new RegExp(`${MENTION}(?:\\s*(?:と|や|・|、|,)\\s*(?:PR\\s*)?${MENTION})*\\s*(は|も|を|の順|の|[：:|])?`, 'g');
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
    .replace(/\[[^[\]\n]*\]\((https:\/\/github\.com\/[^\s()]+)\)/g, '$1 ')
    .replace(/https:\/\/github\.com\/([\w.-]+\/[\w.-]+)\/pull\/(\d+)[\w/#?=&.-]*/g, 'PR $1#$2')
    .replaceAll(`${REPOSITORY}#`, '#')
    .replace(/\[([^[\]\n]*)\]\([^()\n]*\)/g, '$1')
    .replace(/「[^「」\n]*」/g, '')
    .replace(/\*\*/g, '')
    .replace(/issue\s*#\d+/gi, 'issue');
}

function dropAsides(text) {
  return text.replace(/\([^()\n]*\)/g, '').replace(/（[^（）\n]*）/g, '');
}

function listMentions(text) {
  return [...new Set(text.match(new RegExp(MENTION, 'g')))];
}

function findOnlySubject(text) {
  const main = dropAsides(text);
  const subjects = [...main.matchAll(SUBJECT)];
  if (subjects.length !== 1) {
    return undefined;
  }
  const [{ 0: subject, 1: particle, index }] = subjects;
  return { mentions: listMentions(subject), particle, rest: main.slice(index + subject.length).replace(/^[、\s]+/, '') };
}

function findOnlyMention(text) {
  const mentions = listMentions(text);
  return mentions.length === 1 && dropAsides(text).includes(mentions[0]) ? mentions : [];
}

function findMergeTargets(sentence, line, listItems, prose) {
  if (listMentions(sentence).length > 0) {
    const subject = findOnlySubject(sentence);
    return subject?.particle ? subject.mentions : [];
  }
  const listed = /(?:次|以下)の/.test(sentence) ? listItems.flatMap((item) => findOnlySubject(item)?.mentions ?? []) : [];
  return listed.length > 0 ? listed : findOnlyMention(listMentions(line).length > 0 ? line : prose);
}

function findReviewTargets(sentence) {
  const { mentions, particle, rest } = findOnlySubject(sentence) ?? {};
  if (!particle) {
    return [];
  }
  const isTopic = ['は', 'も', '：', ':'].includes(particle);
  const asksDirection = isTopic && DIRECTION_QUESTION.test(rest);
  const asksReview = REQUESTS[isTopic ? 'は' : particle]?.test(rest) && !LATER.test(sentence);
  return asksDirection || asksReview ? mentions : [];
}

function findListAfter(lines, index) {
  const following = lines.slice(index + 1);
  const start = following.findIndex((line) => line.trim() !== '');
  const items = start === -1 ? [] : following.slice(start);
  const end = items.findIndex((line) => !LIST_ITEM.test(line));
  return items.slice(0, end === -1 ? undefined : end);
}

function findAwaitedPullRequests(reply) {
  const prose = readProse(reply);
  const lines = prose.split('\n');
  const awaited = new Map();
  lines.forEach((line, index) => {
    for (const sentence of line.split(/(?<=[。？?！!])/)) {
      const asksMerge = MERGE_QUESTION.test(sentence) || (MERGE_REQUEST.test(sentence) && !LATER.test(sentence));
      const mentions = asksMerge
        ? findMergeTargets(sentence, line, findListAfter(lines, index), prose)
        : findReviewTargets(sentence);
      const numbers = mentions.filter((mention) => mention.startsWith('#')).map((mention) => Number(mention.slice(1)));
      numbers.forEach((number) => awaited.set(number, { number, sentence: sentence.trim() }));
    }
  });
  return [...awaited.values()];
}

module.exports = { findAwaitedPullRequests };
