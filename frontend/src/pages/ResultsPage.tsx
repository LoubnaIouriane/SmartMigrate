import { Badge, Button } from '@radix-ui/themes'
import { Download, PackageCheck } from 'lucide-react'
import { useCallback, useEffect } from 'react'
import { Link, useParams } from 'react-router-dom'
import { errorMessage, projects } from '../api/projects'
import { Feedback, Header } from '../components/common'
import { useAction, useLoad } from '../hooks/useAsync'
import type { Job, Project, Report } from '../types/models'

type Snapshot = { project: Project; job?: Job; report?: Report; warning?: string }
const jobStages = ['TRANSFORMING', 'GENERATED', 'VALIDATING', 'VALIDATED', 'FAILED']

export default function ResultsPage() {
  const { id = '' } = useParams()
  const load = useCallback(async (): Promise<Snapshot> => {
    const project = await projects.get(id)
    const job = jobStages.includes(project.stage) ? await projects.job(id) : undefined
    const report = job?.status === 'VALIDATED' ? await projects.report(id) : undefined
    return { project, job, report }
  }, [id])
  const { value, setValue, error } = useLoad(load)
  const action = useAction()
  const status = value?.job?.status
  const running = status === 'TRANSFORMING' || status === 'VALIDATING'

  useEffect(() => {
    if (!running) return
    let active = true
    let timer: ReturnType<typeof setTimeout>
    async function poll() {
      try {
        const next = await load()
        if (active) setValue(next)
      } catch (failure) {
        if (active) setValue(previous => previous && { ...previous, warning: errorMessage(failure) })
      }
      if (active) timer = setTimeout(poll, 1700)
    }
    timer = setTimeout(poll, 800)
    return () => { active = false; clearTimeout(timer) }
  }, [running, load, setValue])

  const job = value?.job
  const report = value?.report
  const start = (operation: (id: string) => Promise<Job>) => action.run(async () => {
    await operation(id)
    setValue(await load())
  })

  return <>
    <Header title="Résultats de migration" description="Générez les services, lancez la compilation isolée et exportez les sources."
      action={report && <Button asChild size="3"><a href={projects.download(id)}><Download size={17}/> Télécharger le ZIP</a></Button>}/>
    <Feedback error={error || action.error || value?.warning} busy={action.busy || running || (!value && !error)}/>
    {value && <section className="panel">
      <h2>Transformation et validation</h2>
      {job ? <p>{job.message}</p> : <p>{value.project.stage === 'APPROVED' ? 'Le découpage est validé.' :
        <Link to={`/projets/${id}/decoupage`}>Validez le découpage pour lancer la transformation.</Link>}</p>}
      {(value.project.stage === 'APPROVED' || status === 'FAILED') &&
        <Button disabled={action.busy} onClick={() => start(projects.transform)}>Générer les services</Button>}
      {(status === 'GENERATED' || status === 'VALIDATED') &&
        <Button disabled={action.busy} onClick={() => start(projects.validate)}>{report ? 'Relancer la compilation' : 'Compiler les services'}</Button>}
    </section>}
    {job && job.services.length > 0 && <section className="panel">
      <h2>Services générés</h2>
      <ul className="service-list">{job.services.map(service => {
        const build = report?.builds.find(item => item.service === service)
        return <li key={service}><div><PackageCheck size={18}/><strong>{service}</strong><Badge color={build?.status === 'PASSED' ? 'green' : build ? 'amber' : 'gray'}>
          {build ? { PASSED: 'Compilation réussie', FAILED: 'Compilation en échec', TIMEOUT: 'Délai dépassé', UNAVAILABLE: 'Compilateur indisponible' }[build.status] : 'Généré'}
        </Badge></div>{build && <details><summary>Journal Maven</summary><pre>{build.log || 'Journal vide.'}</pre></details>}</li>
      })}</ul>
    </section>}
    {job && job.notes.length > 0 && <section className="panel"><h2>Rapport de transformation</h2>
      <ul className="relation-list">{job.notes.map((note, index) => <li key={index}>{note}</li>)}</ul></section>}
  </>
}
