import { Boxes, GitBranch, PackageCheck } from 'lucide-react'
import { ActionLink } from '../components/common'

const steps = [
  { icon: GitBranch, title: 'Examiner les dépendances', text: 'Identifiez les composants Spring et explorez les références entre les classes Java.' },
  { icon: Boxes, title: 'Ajuster les frontières', text: 'Répartissez les composants entre les services et mesurez les relations qui traversent les frontières.' },
  { icon: PackageCheck, title: 'Vérifier et exporter', text: 'Générez les projets Spring Boot, consultez la compilation et téléchargez le rapport de migration.' },
]

export default function HomePage() {
  return <>
    <section className="hero">
      <div><p className="eyebrow">Migration Java / Spring Boot</p>
      <h1>Du monolithe aux microservices.</h1>
      <p>Importez le code source, validez le découpage et générez des projets Spring Boot indépendants depuis un même espace de travail.</p>
      <ActionLink to="/import">Importer un projet</ActionLink></div>
      <div className="hero-diagram" aria-hidden="true">
        <div className="diagram-source"><Boxes size={31}/><span>Monolithe Java</span></div>
        <div className="diagram-lines"/>
        <div className="diagram-targets"><span>Application A</span><span>Application B</span></div>
      </div>
    </section>
    <section className="feature-grid">{steps.map(({ icon: Icon, title, text }) =>
      <article className="panel feature" key={title}><Icon size={25}/><h2>{title}</h2><p>{text}</p></article>)}</section>
  </>
}
