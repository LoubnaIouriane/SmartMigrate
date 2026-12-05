import { Button, Tabs, TextField } from '@radix-ui/themes'
import { FileArchive, GitBranch, UploadCloud } from 'lucide-react'
import { useState, type FormEvent } from 'react'
import { useNavigate } from 'react-router-dom'
import { projects } from '../api/projects'
import { Feedback, Header } from '../components/common'
import { useAction } from '../hooks/useAsync'

export default function ProjectImportPage() {
  const action = useAction()
  const navigate = useNavigate()
  const [file, setFile] = useState<File>()
  const [url, setUrl] = useState('')
  function submit(event: FormEvent, mode: 'zip' | 'git') {
    event.preventDefault()
    void action.run(async () => {
      if (mode === 'zip' && !file) throw new Error('Choisissez une archive ZIP.')
      if (mode === 'zip' && file!.size > 24 * 1024 * 1024) throw new Error('Taille maximale : 24 Mio.')
      const project = mode === 'zip' ? await projects.zip(file!) : await projects.git(url.trim())
      navigate(`/projets/${project.id}/analyse`)
    })
  }

  return <>
    <Header title="Importer un monolithe" description="Projet Spring Boot monomodule avec un pom.xml et des sources Java dans src/main/java."/>
    <section className="panel import-panel">
      <Tabs.Root defaultValue="zip">
        <Tabs.List><Tabs.Trigger value="zip"><FileArchive size={17}/>Archive ZIP</Tabs.Trigger><Tabs.Trigger value="git"><GitBranch size={17}/>Dépôt Git</Tabs.Trigger></Tabs.List>
        <Tabs.Content value="zip">
          <form onSubmit={e => submit(e, 'zip')} className="form-stack">
            <label className="file-picker"><UploadCloud size={30}/><strong>Choisir une archive ZIP</strong><span>24 Mio maximum</span>
              <input type="file" accept=".zip,application/zip" required onChange={e => setFile(e.target.files?.[0])}/></label>
            <Button size="3" disabled={action.busy}>Importer l’archive</Button>
          </form>
        </Tabs.Content>
        <Tabs.Content value="git">
          <form onSubmit={e => submit(e, 'git')} className="form-stack">
            <label htmlFor="repo">Adresse d’un dépôt GitHub public</label>
            <TextField.Root id="repo" size="3" type="url" required value={url} onChange={e => setUrl(e.target.value)} placeholder="https://github.com/organisation/depot"/>
            <Button size="3" disabled={action.busy}>Importer le dépôt</Button>
          </form>
        </Tabs.Content>
      </Tabs.Root>
      <Feedback {...action}/>
    </section>
  </>
}
