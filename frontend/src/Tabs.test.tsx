import { useState } from 'react'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { expect, it } from 'vitest'
import Tabs from './Tabs'

function Example() {
  const [tab, setTab] = useState('a')
  return (
    <Tabs
      label="Exemplo"
      selected={tab}
      onSelect={setTab}
      tabs={[
        { id: 'a', label: 'Primeiro', content: <p>um</p> },
        { id: 'b', label: 'Segundo', count: 3, content: <p>dois</p> },
      ]}
    />
  )
}

it('moves between tabs with the arrow keys, wrapping around', async () => {
  const user = userEvent.setup()
  render(<Example />)

  await user.click(screen.getByRole('tab', { name: 'Primeiro' }))
  await user.keyboard('{ArrowRight}')
  expect(screen.getByRole('tab', { name: 'Segundo 3' })).toHaveFocus()
  expect(screen.getByText('dois')).toBeVisible()
  expect(screen.getByText('um')).not.toBeVisible()

  await user.keyboard('{ArrowRight}')
  expect(screen.getByRole('tab', { name: 'Primeiro' })).toHaveFocus()
  expect(screen.getByText('um')).toBeVisible()
})
