import { Badge, Button, Tabs, TextField } from '@radix-ui/themes'
import { useCallback, useState } from 'react'
import { useParams } from 'react-router-dom'
import { projects } from '../api/projects'
import { DependencyGraph } from '../components/DependencyGraph'
import { ActionLink, Feedback, Header, Status } from '../components/common'
import { useAction, useLoad } from '../hooks/useAsync'
import type { Analysis } from '../types/models'

export default function AnalysisPage() {
  const { id = '' } = useParams()
  const loader = useCallback(async () => {
    const project = await projects.get(id)
    return { project, analysis: project.stage === 'IMPORTED' ? undefined : await projects.analysis(id) }
  }, [id])
  const { value, setValue, error } = useLoad(loader)
  const action = useAction()
  const [query, setQuery] = useState('')
  const analysis: Analysis | undefined = value?.analysis
  return <>
    <Header title={value?.project.name ?? 'Analyse'} description="Composants Spring et références statiques détectées dans les sources."
      action={analysis && <ActionLink to={`/projets/${id}/decoupage`}>Découpage</ActionLink>}/>
    <Feedback error={error || action.error} busy={(!value && !error) || action.busy}/>
    {value && !analysis && <section className="panel"><Status stage={value.project.stage}/>
      <h2>Analyser les sources Java</h2><p>L’analyse parcourt le code, les types et les appels identifiables depuis leurs déclarations.</p>
      <Button size="3" disabled={action.busy} onClick={() => action.run(async () => {
        const result = await projects.analyze(id)
        setValue({ project: await projects.get(id), analysis: result })
      })}>Lancer l’analyse</Button>
    </section>}
    {analysis && <section className="panel">
      <Tabs.Root defaultValue="types">
        <Tabs.List><Tabs.Trigger value="types">Composants ({analysis.components.length})</Tabs.Trigger><Tabs.Trigger value="graph">Graphe</Tabs.Trigger><Tabs.Trigger value="edges">Relations ({analysis.edges.length})</Tabs.Trigger></Tabs.List>
        <Tabs.Content value="types">
          <TextField.Root className="filter" aria-label="Filtrer les composants" placeholder="Filtrer par nom, type ou package" value={query} onChange={e => setQuery(e.target.value)}/>
          <div className="table-wrap"><table><thead><tr><th>Nom</th><th>Type</th><th>Package</th><th>Annotations</th></tr></thead><tbody>
            {analysis.components.filter(c => (c.id + ' ' + c.kind).toLowerCase().includes(query.toLowerCase())).map(c =>
              <tr key={c.id}><td>{c.name}</td><td><Badge>{c.bootstrap ? 'DÉMARRAGE' : c.kind}{c.interfaceType ? ' / INTERFACE' : ''}</Badge></td>
                <td className="mono" title={c.file}>{c.packageName}</td><td>{c.annotations.join(', ') || '—'}</td></tr>)}
          </tbody></table></div>
        </Tabs.Content>
        <Tabs.Content value="graph"><DependencyGraph analysis={analysis}/></Tabs.Content>
        <Tabs.Content value="edges"><div className="table-wrap"><table><thead><tr><th>Source</th><th>Cible</th><th>Poids</th></tr></thead><tbody>
          {analysis.edges.map(e => <tr key={e.from + e.to}><td className="mono">{e.from}</td><td className="mono">{e.to}</td><td>{e.weight}</td></tr>)}
        </tbody></table></div></Tabs.Content>
      </Tabs.Root>
    </section>}
  </>
}
