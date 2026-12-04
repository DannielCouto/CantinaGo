import { SPACES, type Space } from './spaces'

interface Props {
  name: string
  spaces: Space[]
  onChoose: (space: Space) => void
}

/** SCRUM-574: who has more than one role picks what to do, instead of seeing everything at once. */
export default function SpaceChooser({ name, spaces, onChoose }: Props) {
  return (
    <section aria-label="Escolher o espaço" className="chooser">
      <h2>Olá, {name.split(' ')[0]}. O que vais fazer?</h2>
      <div className="choices">
        {spaces.map((s) => (
          <button key={s} type="button" className="choice" data-space={s} onClick={() => onChoose(s)}>
            <span className="choice-action">{SPACES[s].action}</span>{' '}
            <span className="choice-desc">{SPACES[s].description}</span>
          </button>
        ))}
      </div>
    </section>
  )
}
