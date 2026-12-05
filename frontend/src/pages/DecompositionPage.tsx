import { Badge, Button, TextField } from '@radix-ui/themes'
import { useCallback, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { projects } from '../api/projects'
import { ActionLink, Feedback, Header } from '../components/common'
import { useAction, useLoad } from '../hooks/useAsync'
import type { Group } from '../types/models'
import { moveComponent } from '../utils/groups'

export default function DecompositionPage() {
  const { id = '' } = useParams()
  const load = useCallback(async () => {
    const project = await projects.get(id)
    const plan = ['IMPORTED', 'ANALYZED'].includes(project.stage) ? undefined : await projects.plan(id)
    return { project, plan }
  }, [id])
  const { value, setValue, error } = useLoad(load)
  const action = useAction()
  const [draft, setDraft] = useState<Group[]>()
  const plan = value?.plan
  const groups = draft ?? plan?.groups ?? []
  const locked = ['TRANSFORMING', 'GENERATED', 'VALIDATING', 'VALIDATED'].includes(value?.project.stage ?? '')
  const analysisPath = `/projets/${id}/analyse`
  const resultsPath = `/projets/${id}/resultats`
  function save(approve: boolean) {
    if (!value) return
    void action.run(async () => {
      let next = draft ? await projects.save(id, draft.filter(group => group.components.length > 0)) : plan
      if (approve) next = await projects.approve(id)
      setValue({ project: await projects.get(id), plan: next })
      setDraft(undefined)
      action.setMessage(approve ? 'Découpage validé.' : 'Modifications enregistrées.')
    })
  }

  return <>
    <Header title="Découpage" description="Attribuez chaque composant métier à un service, puis validez la proposition."
      action={plan?.approved && !draft && <ActionLink to={resultsPath}>Résultats</ActionLink>}/>
    <Feedback error={error || action.error} busy={(!value && !error) || action.busy} message={action.message}/>
    {value?.project.stage === 'IMPORTED' && <p className="panel"><Link to={analysisPath}>Lancez d’abord l’analyse.</Link></p>}
    {value?.project.stage === 'ANALYZED' && <section className="panel">
      <h2>Calculer une proposition</h2><p>Les packages métier et les poids du graphe déterminent les groupes candidats.</p>
      <Button disabled={action.busy} onClick={() => action.run(async () => {
        const next = await projects.propose(id)
        setValue({ project: await projects.get(id), plan: next })
      })}>Proposer un découpage</Button>
    </section>}
    {plan && value && <>
      <div className="toolbar">
        <Badge size="2">{groups.length} service(s)</Badge>
        <Badge size="2" color={plan.approved && !draft ? 'green' : 'amber'}>{draft ? 'Modifications en cours' : plan.approved ? 'Validé' : 'À valider'}</Badge>
        {!locked && <div className="controls">
          <Button variant="outline" disabled={!draft || action.busy} onClick={() => save(false)}>Enregistrer</Button>
          <Button disabled={action.busy || plan.approved && !draft} onClick={() => save(true)}>Valider le découpage</Button>
        </div>}
      </div>
      <div className="group-grid">{groups.map((group, index) => <section className="panel" key={index}>
        <label className="group-label" htmlFor={`group-${index}`}>Nom du service</label>
        <TextField.Root id={`group-${index}`} size="3" disabled={locked || action.busy} value={group.name}
          onChange={e => setDraft(groups.map((g, i) => i === index ? { ...g, name: e.target.value } : g))}/>
        <ul className="component-list">{group.components.map(component =>
          <li key={component}><span title={component}>{component.split('.').at(-1)}</span>
            <select aria-label={`Service de ${component}`} value={index} disabled={locked || action.busy || groups.length < 2}
              onChange={e => setDraft(moveComponent(groups, component, Number(e.target.value)))}>
              {groups.map((g, i) => <option value={i} key={i}>{g.name || `Service ${i + 1}`}</option>)}
            </select>
          </li>)}</ul>
      </section>)}</div>
      <section className="panel">
        <h2>Relations entre services</h2>
        <p>{draft ? 'Les indicateurs ci-dessous correspondent au dernier découpage enregistré.' :
          `Poids interne : ${plan.internalWeight} · Poids interservices : ${plan.crossWeight}`}</p>
        {plan.crossings.length === 0 ? <p>Aucune relation interservice détectée.</p> :
          <ul className="relation-list">{plan.crossings.map(edge => <li key={edge.from + edge.to}>{edge.from} → {edge.to} <Badge>{edge.weight}</Badge></li>)}</ul>}
      </section>
    </>}
  </>
}
