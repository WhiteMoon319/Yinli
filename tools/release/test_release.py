import hashlib
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
from zipfile import ZipFile

import prepare
import publish
import prepare


class ReleaseTests(unittest.TestCase):
    def test_version(self):
        config = 'versionCode = 38\nversionName = "2.6.1"'
        self.assertEqual(('2.6.1', 38), prepare.version_info(config, 'v2.6.1'))
        for tag in ('v2.6', 'v2.6.10', 'v2.6.1-beta', '../main'):
            with self.assertRaises(ValueError):
                prepare.version_info(config, tag)
        with self.assertRaises(ValueError):
            prepare.version_info(config + '\nversionName = "2.7"')

    def test_notes(self):
        text = '## 未发布\nnew\n## 2.6.10 · xxx\nother\n## 2.6.1\n- only\n## 2.6\nold'
        self.assertEqual('- only', prepare.section(text, '2.6.1'))
        for s in ('', '## 2.6.1\n\n## 2.6\nold', text + '\n## 2.6.1\nduplicate'):
            with self.assertRaises(ValueError):
                prepare.section(s, '2.6.1')

    def test_notes_fallback_and_heading_formats(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            (root/'CHANGELOG.md').write_text('## [Unreleased]\n- pending change\n## [2.6.1] - date\n- tagged change\n## 2.6 · title\n- old')
            with patch.object(prepare, 'ROOT', root):
                self.assertIn('- tagged change', prepare.notes('2.6.1', 38))
                self.assertNotIn('old', prepare.notes('2.6.1', 38))
                self.assertIn('- pending change', prepare.notes('2.6.2', 39))
            (root/'CHANGELOG.md').write_text('## [Unreleased]\n\n## 2.6\n- old')
            with patch.object(prepare, 'ROOT', root), self.assertRaisesRegex(ValueError, '未发布'):
                prepare.notes('2.6.2', 39)
            (root/'CHANGELOG.md').write_text('## 2.6.2\n- text')
            with patch.object(prepare, 'ROOT', root):
                self.assertIn('- text', prepare.notes('2.6.2', 39))

    def test_folia_release_cache_reuses_only_the_pinned_archive(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            checkout = root/'repo'
            out = root/'distribution'
            (checkout/'src/main/kotlin/io/github/whitemoon319/yinli').mkdir(parents=True)
            fake_sha = hashlib.sha256(b'archive').hexdigest()
            (checkout/'src/main/kotlin/io/github/whitemoon319/yinli/FoliaPackSpec.kt').write_text(
                'internal object FoliaPackSpec { const val NAME = "Yinli-Folia-'+fake_sha[:16]+'.zip"; '
                'const val SIZE = 7L; const val SHA256 = "'+fake_sha+'" }')
            (checkout/'src/main/kotlin/io/github/whitemoon319/yinli/StagePack.kt').write_text('internal const val stageTag = "v2.4"')
            (checkout/'build/folia-release-cache').mkdir(parents=True)
            cached = checkout/'build/folia-release-cache'/('Yinli-Folia-'+fake_sha[:16]+'.zip')
            cached.write_bytes(b'archive')
            with patch.object(prepare, 'ROOT', checkout), patch.object(prepare, 'OUT', out), \
                 patch.object(prepare, 'KOTLIN', checkout/'src/main/kotlin/io/github/whitemoon319/yinli'), \
                 patch.object(prepare, 'fetch', side_effect=AssertionError('cache should hit')):
                result = prepare.folia()
            self.assertEqual(b'archive', result.read_bytes())
            cached.write_bytes(b'invalid')
            result.write_bytes(b'invalid')
            with patch.object(prepare, 'ROOT', checkout), patch.object(prepare, 'OUT', out), \
                 patch.object(prepare, 'KOTLIN', checkout/'src/main/kotlin/io/github/whitemoon319/yinli'), \
                 patch.object(prepare, 'fetch', side_effect=lambda tag, name, path: Path(path).write_bytes(b'archive')) as fetch:
                prepare.folia()
            self.assertEqual(1, fetch.call_count)
            self.assertEqual(b'archive', cached.read_bytes())

    def test_monotonic(self):
        self.assertTrue(publish.newer('v2.10', 'v2.9', False))
        self.assertTrue(publish.newer('38-2.6.1', '37-2.6', True))
        self.assertFalse(publish.newer('v2.6.0', 'v2.6', False))
        self.assertFalse(publish.newer('37-2.6.1', '37-2.6', True))
        self.assertFalse(publish.newer('38-2.5', '37-2.6', True))

    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.apk = Path(temp.name) / 'Yinli-2.6.1.apk'
        self.apk.write_bytes(b'fixture')
        self.main = publish.Release(prepare.MAIN, 'v2.6.1', '音璃 2.6.1', 'notes', [self.apk], 'abc')
        self.module = publish.Release(prepare.MODULE, '38-2.6.1', '2.6.1', 'notes', [self.apk], 'def')
        self.items = {}
        self.changes = []
        self.tags = {}

    def api(self, repo, endpoint, *, data=None, patch=False, upload=None):
        item = self.items.get(repo)
        if endpoint == 'git/ref/heads/main':
            return {'object': {'sha': 'abc' if repo == prepare.MAIN else 'def'}}
        if endpoint.startswith('git/matching-refs/'):
            return self.tags.get(repo, [])
        if endpoint == 'releases/latest':
            if item and not item['draft']:
                return item
            return {'tag_name': 'v2.6' if repo == prepare.MAIN else '37-2.6'}
        if endpoint == 'releases?per_page=100':
            return [item] if item else []
        if data is not None or upload is not None:
            self.changes.append((repo, endpoint + ('/assets' if upload else '')))
        if endpoint == 'releases':
            self.items[repo] = dict(data, id=1, assets=[], html_url='mock')
            return self.items[repo]
        if upload:
            item['assets'].append(dict(name=upload.name, state='uploaded', size=upload.stat().st_size,
                                       digest='sha256:'+hashlib.sha256(upload.read_bytes()).hexdigest()))
        if patch:
            item.update(data)
            self.tags[repo] = [dict(ref='refs/tags/'+item['tag_name'],
                                    object=dict(type='commit', sha=item['target_commitish']))]
        return item

    def run_both(self):
        with patch.object(publish, 'api', self.api):
            publish.deliver([self.main, self.module])

    def test_drafts_before_publish_and_rerun(self):
        self.run_both()
        self.assertEqual([e for _, e in self.changes], ['releases', 'releases/1/assets',
                         'releases', 'releases/1/assets', 'releases/1', 'releases/1'])
        self.changes.clear()
        self.run_both()
        self.assertFalse(self.changes)
        self.apk.write_bytes(b'different')
        with self.assertRaises(ValueError):
            self.run_both()
        self.assertFalse(self.changes)

    def test_already_published_is_read_only_even_when_main_advanced(self):
        self.run_both()
        self.changes.clear()
        def advanced(repo, endpoint, **kw):
            if endpoint == 'git/ref/heads/main':
                return {'object': {'sha': 'newer-commit'}}
            return self.api(repo, endpoint, **kw)
        with patch.object(publish, 'api', advanced):
            publish.deliver([self.main, self.module])
        self.assertFalse(self.changes)

    def test_foreign_tag_blocks_both(self):
        self.tags[prepare.MODULE] = [dict(ref='refs/tags/38-2.6.1', object=dict(type='commit', sha='bad'))]
        with self.assertRaises(ValueError):
            self.run_both()
        self.assertFalse(self.changes)

    def test_partial_upload_keeps_drafts(self):
        def interrupted(repo, endpoint, **kw):
            if repo == prepare.MODULE and kw.get('upload'):
                raise OSError('interrupted')
            return self.api(repo, endpoint, **kw)
        with patch.object(publish, 'api', interrupted), self.assertRaises(OSError):
            publish.deliver([self.main, self.module])
        self.assertTrue(all(item['draft'] for item in self.items.values()))
        self.run_both()
        self.assertEqual(len(self.items[prepare.MAIN]['assets']), 1)


if __name__ == '__main__':
    unittest.main()
