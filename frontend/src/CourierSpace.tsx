import { useState } from 'react'
import CourierPanel from './CourierPanel'
import DeliveriesPanel from './DeliveriesPanel'
import EarningsPanel from './EarningsPanel'
import FreeTimePanel from './FreeTimePanel'
import Tabs from './Tabs'

interface Props {
  token: string
}

/** Everything a courier works with, one thing at a time. */
export default function CourierSpace({ token }: Props) {
  const [tab, setTab] = useState<'deliveries' | 'ebike' | 'earnings' | 'freeTime'>('deliveries')
  const [carrying, setCarrying] = useState(0)

  return (
    <Tabs
      label="Espaço do estafeta"
      selected={tab}
      onSelect={setTab}
      tabs={[
        {
          id: 'deliveries',
          label: 'Entregas',
          count: carrying,
          content: <DeliveriesPanel token={token} onCarryingChange={setCarrying} />,
        },
        { id: 'ebike', label: 'E-bike', content: <CourierPanel token={token} /> },
        { id: 'earnings', label: 'Ganhos', content: <EarningsPanel token={token} /> },
        { id: 'freeTime', label: 'Tempos livres', content: <FreeTimePanel token={token} /> },
      ]}
    />
  )
}
