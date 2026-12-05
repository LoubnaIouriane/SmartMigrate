import { Badge, Button, Callout } from '@radix-ui/themes'
import { ArrowRight, CircleAlert, CircleCheck, LoaderCircle } from 'lucide-react'
import type { ReactNode } from 'react'
import { Link, NavLink, Outlet, useParams } from 'react-router-dom'
import { stageLabel, type Stage } from '../types/models'

export function Header({ title, description, action }: { title: string; description: string; action?: ReactNode }) {
  return <header className="page-head"><div><h1>{title}</h1><p>{description}</p></div>{action}</header>
}
export function ActionLink({ to, children }: { to: string; children: ReactNode }) {
  return <Button asChild size="3"><Link to={to}>{children}<ArrowRight size={17}/></Link></Button>
}
export function Feedback({ error, message, busy }: { error?: string; message?: string; busy?: boolean }) {
  if (error) return <Callout.Root color="red" role="alert"><Callout.Icon><CircleAlert size={18}/></Callout.Icon><Callout.Text>{error}</Callout.Text></Callout.Root>
  if (busy) return <div className="notice" role="status"><LoaderCircle size={18} className="animate-spin"/>Opération en cours…</div>
  if (message) return <Callout.Root color="green" role="status"><Callout.Icon><CircleCheck size={18}/></Callout.Icon><Callout.Text>{message}</Callout.Text></Callout.Root>
  return null
}
export function Status({ stage }: { stage: Stage }) {
  return <Badge color={stage === 'FAILED' ? 'red' : stage === 'VALIDATED' || stage === 'APPROVED' ? 'green' : 'teal'}>{stageLabel[stage]}</Badge>
}
export function ProjectLayout() {
  const { id } = useParams()
  return <><nav className="project-nav" aria-label="Étapes du projet">
    <Link to="/projets">Projets</Link>
    <NavLink to={`/projets/${id}/analyse`}>Analyse</NavLink>
    <NavLink to={`/projets/${id}/decoupage`}>Découpage</NavLink>
    <NavLink to={`/projets/${id}/resultats`}>Résultats</NavLink>
  </nav><Outlet key={id}/></>
}
