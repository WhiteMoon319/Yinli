// Only the helper used by kw/musicSearch.js is needed from the upstream kw util.

export const formatSinger = (rawData) => String(rawData ?? '').replace(/&/g, '、')

export default { formatSinger }
