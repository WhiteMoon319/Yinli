"""Publish the validated distribution using GitHub CLI, never replacing a public asset."""
import json
import os
import re
import subprocess
import sys

from prepare import MAIN, MODULE, OUT, digest, git, inspect_apk, notes, require, stage_info, verify_source, version


def api(repo, endpoint, *, data=None, patch=False, upload=None):
    env = os.environ.copy()
    token = env.pop('MODULE_TOKEN', '')
    if repo == MODULE and token:
        env['GH_TOKEN'] = token
    if repo == MODULE and os.getenv('GITHUB_ACTIONS'):
        require(token, '双仓发布缺少 MODULE_TOKEN')
    path = f'repos/{repo}/{endpoint}'
    args = ['gh', 'api']
    payload = None
    if upload:
        path = 'https://uploads.github.com/' + path + '/assets?name=' + upload.name
        args += ['-X', 'POST', '-H', 'Content-Type: application/octet-stream', '--input', str(upload)]
    elif data is not None:
        payload = json.dumps(data).encode()
        args += ['-X', 'PATCH' if patch else 'POST', '--input', '-']
    result = subprocess.run([*args, path], input=payload, env=env, stdout=subprocess.PIPE, check=True,
                            timeout=240 if upload else 50)
    return json.loads(result.stdout)


def newer(tag, latest, module):
    def parse(value):
        m = re.fullmatch(r'(\d+)-(\d+\.\d+(?:\.\d+)?)' if module else r'v(\d+\.\d+(?:\.\d+)?)', value)
        require(m, '不支持的正式标签 '+value)
        nums = tuple(map(int, m.groups()[-1].split('.')))
        return (int(m[1]) if module else 0, nums + (0,) * (3-len(nums)))
    code, ver = parse(tag)
    old_code, old_ver = parse(latest)
    return ver > old_ver and (not module or code > old_code)


def tag_commit(repo, tag):
    refs = api(repo, 'git/matching-refs/tags/'+tag)
    for ref in refs:
        if ref['ref'] == 'refs/tags/'+tag:
            obj = ref['object']
            if obj['type'] == 'tag':
                obj = api(repo, 'git/tags/'+obj['sha'])['object']
            require(obj['type'] == 'commit', '标签并未指向提交')
            return obj['sha']
    return None


def validate_assets(release, assets, complete):
    remote = {a['name']: a for a in release['assets']}
    require(len(remote) == len(release['assets']) and remote.keys() <= assets.keys(), '存在额外附件，保留原发布')
    if complete:
        require(remote.keys() == assets.keys(), '发布附件不完整')
    for name, item in remote.items():
        path = assets[name]
        require(item['state'] == 'uploaded' and item['size'] == path.stat().st_size
                and item['digest'] == 'sha256:'+digest(path), '同名附件不一致，停止发布 '+name)
    return remote


class Release:
    def __init__(self, repo, tag, title, body, files, commit):
        self.repo, self.tag, self.title, self.body = repo, tag, title, body
        self.files = {p.name: p for p in files}
        self.commit = commit
        self.item = None

    def check(self, item, complete=False):
        require(item['tag_name'] == self.tag and item['name'] == self.title and not item['prerelease']
                and item['target_commitish'] == self.commit
                and (item['body'] or '').replace('\r\n', '\n').strip() == self.body.strip(),
                f'{self.repo} 版本、提交或说明不符，保留原发布')
        return validate_assets(item, self.files, complete or not item['draft'])

    def preflight(self):
        info = api(self.repo, 'git/ref/heads/main')
        tip = info['object']['sha']
        existing = tag_commit(self.repo, self.tag)
        require(existing in (None, self.commit), self.tag+' 已指向其他提交')
        latest = api(self.repo, 'releases/latest')['tag_name']
        rows = [r for r in api(self.repo, 'releases?per_page=100') if r['tag_name'] == self.tag]
        require(len(rows) <= 1, '存在重复的草稿或发布')
        self.item = None
        if rows:
            self.item = rows[0]
            self.check(self.item)
        if latest == self.tag:
            require(self.item and not self.item['draft'] and existing == self.commit, '已发布的版本不能重新创建')
        else:
            require(tip == self.commit, self.repo+' 的 main 已变化，请从最新提交发版')
            require(newer(self.tag, latest, self.repo == MODULE), f'{self.tag} 必须高于 {latest}')
        print('预检通过', self.repo, self.tag, self.commit, flush=True)

    def stage(self):
        if self.item is None:
            self.item = api(self.repo, 'releases', data=dict(tag_name=self.tag, target_commitish=self.commit,
                            name=self.title, body=self.body, draft=True, prerelease=False))
        uploaded = self.check(self.item)
        if not self.item['draft']:
            return
        endpoint = 'releases/'+str(self.item['id'])
        for name, path in self.files.items():
            if name not in uploaded:
                print('正在上传', self.repo, name, flush=True)
                api(self.repo, endpoint, upload=path)
        self.item = api(self.repo, endpoint)
        self.check(self.item, complete=True)

    def publish(self):
        if self.item['draft']:
            endpoint = 'releases/'+str(self.item['id'])
            item = api(self.repo, endpoint)
            self.check(item, complete=True)
            require(item['draft'] and tag_commit(self.repo, self.tag) in (None, self.commit), '草稿或标签已变化')
            require(api(self.repo, 'git/ref/heads/main')['object']['sha'] == self.commit, 'main 已变化')
            latest = api(self.repo, 'releases/latest')['tag_name']
            require(newer(self.tag, latest, self.repo == MODULE), '正式版已变化，停止发布')
            api(self.repo, endpoint, data=dict(draft=False, make_latest='true'), patch=True)
        public = api(self.repo, 'releases/tags/'+self.tag)
        self.check(public, complete=True)
        require(not public['draft'] and tag_commit(self.repo, self.tag) == self.commit, '发布后标签校验失败')
        require(api(self.repo, 'releases/latest')['id'] == public['id'], '请检查 Latest 标记')
        print('已确认', public['html_url'], flush=True)


def publish(both):
    ver, code = version()
    head = git('rev-parse', 'HEAD')
    require(not git('status', '--porcelain') and (OUT/'commit.txt').read_text().strip() == head, '工作树或提交已变化')
    apk = OUT / f'Yinli-{ver}.apk'
    inspect_apk(apk, ver, code, True)
    name, size, sha = stage_info()
    stage = OUT / name
    require(stage.stat().st_size == size and digest(stage) == sha, '舞台包不一致')
    assets = [apk, OUT / f'Yinli-{ver}-source.zip', stage]
    verify_source(assets[1])
    sums = OUT / 'SHA256SUMS.txt'
    require(sums.read_text() == ''.join(f'{digest(p)}  {p.name}\n' for p in assets), '附件校验清单不一致')
    body = notes(ver, code) + f'\n\nAPK SHA-256 `{digest(apk)}`\n'
    require((OUT/'release-notes.md').read_text() == body, '发布说明不一致')
    releases = [Release(MAIN, 'v'+ver, '音璃 '+ver, body, [*assets, sums], head)]
    if both:
        target = api(MODULE, 'git/ref/heads/main')['object']['sha']
        releases.append(Release(MODULE, f'{code}-{ver}', ver, body, [apk], target))
    deliver(releases)


def deliver(releases):
    # Complete both drafts before making either one public. Keep partial runs resumable.
    for step in ('preflight', 'stage', 'publish'):
        for release in releases:
            getattr(release, step)()


if __name__ == '__main__':
    require(sys.argv[1:] in (['--both'], ['--main-only']), '必须明确选择发布目标')
    publish(sys.argv[1] == '--both')
